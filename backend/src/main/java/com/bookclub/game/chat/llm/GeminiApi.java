package com.bookclub.game.chat.llm;

import lombok.extern.slf4j.Slf4j;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemini REST 호출의 바깥쪽: 키 헤더, 호출 간격(5초 이상), 429·5xx 재시도.
 * <ul>
 *   <li>키는 URL 이 아니라 x-goog-api-key 헤더로만 보낸다 → URL 이 로그·예외에 찍혀도 키는 안 나옴.</li>
 *   <li>429 는 기다리지 않고 바로 포기 (응답의 retryDelay 는 예외에 담아 올림). 5xx·연결 오류만 재시도.</li>
 *   <li>예외·로그에는 상태 코드만 남기고 요청/응답 본문은 넣지 않는다.</li>
 * </ul>
 */
@Slf4j
public class GeminiApi {

    static final long MAX_WAIT_MS = 90_000;
    private static final long BACKOFF_BASE_MS = 5_000;
    private static final Pattern ERROR_STATUS = Pattern.compile("\"status\"\\s*:\\s*\"([A-Z_]+)\"");
    private static final Pattern RETRY_DELAY = Pattern.compile("\"retryDelay\"\\s*:\\s*\"([0-9.]+)s\"");
    private static final int ERROR_BODY_LIMIT = 8 * 1024;
    /** 응답 헤더가 온 뒤 본문(스트림 포함)을 다 읽기까지의 상한. HttpRequest.timeout 은 헤더까지만 본다 */
    private static final Duration BODY_TIMEOUT = Duration.ofSeconds(120);

    private final LlmProperties props;
    private final MinIntervalGate gate;
    private final LongConsumer sleeperMs;
    Duration bodyTimeout = BODY_TIMEOUT; // 테스트에서 줄임
    /** 재시도 직전에 부름. 서버 전체 호출 한도가 찼으면 여기서 예외 */
    Runnable beforeRetry = () -> { };
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public GeminiApi(LlmProperties props) {
        this(props, new MinIntervalGate(props.minIntervalMs()), MinIntervalGate::sleep);
    }

    GeminiApi(LlmProperties props, MinIntervalGate gate, LongConsumer sleeperMs) {
        this.props = props;
        this.gate = gate;
        this.sleeperMs = sleeperMs;
    }

    /** generateContent 한 번. 응답 본문 JSON 문자열 */
    public String generate(String jsonBody) {
        try (InputStream in = send("generateContent", jsonBody, Duration.ofSeconds(120))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new LlmException("Gemini 응답을 읽지 못함", e);
        }
    }

    /** streamGenerateContent(SSE). 호출한 쪽이 스트림을 닫는다 */
    public InputStream stream(String jsonBody) {
        return send("streamGenerateContent?alt=sse", jsonBody, Duration.ofSeconds(120));
    }

    private InputStream send(String method, String jsonBody, Duration timeout) {
        URI uri = URI.create(props.baseUrl() + "/v1beta/models/" + props.model() + ":" + method);
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout)
                .header("content-type", "application/json")
                .header("x-goog-api-key", props.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8)).build();

        for (int attempt = 0; ; attempt++) {
            gate.await();
            long waitMs;
            String reason;
            try {
                HttpResponse<InputStream> res = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                int status = res.statusCode();
                if (status == 200) return new DeadlineInputStream(res.body(), bodyTimeout);
                String body = readLimited(new DeadlineInputStream(res.body(), bodyTimeout));
                if (status == 429) {
                    if (body.contains("PerDay")) {
                        throw new LlmException("Gemini 일일 무료 한도 소진 (HTTP 429)", 429, true, 3600);
                    }
                    throw new LlmException("Gemini 분당 한도 초과 (HTTP 429)", 429, false, retryAfterSec(body));
                } else if (status == 500 || status == 502 || status == 503 || status == 504) {
                    waitMs = backoffMs(attempt);
                    reason = "HTTP " + status + statusOf(body);
                } else {
                    throw new LlmException("Gemini 호출 실패 (HTTP " + status + ")", status, false);
                }
                if (waitMs > MAX_WAIT_MS) {
                    throw new LlmException("Gemini 대기 시간이 너무 김 (" + reason + ")", status, false);
                }
            } catch (IOException e) {
                waitMs = backoffMs(attempt);
                reason = "연결 오류 " + e.getClass().getSimpleName();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LlmException("Gemini 호출 중 인터럽트", e);
            }
            if (attempt >= props.maxRetries()) {
                throw new LlmException("Gemini 호출 실패, 재시도 소진 (" + reason + ")");
            }
            log.warn("Gemini {} → {}초 뒤 재시도 ({}/{})", reason, waitMs / 1000, attempt + 1, props.maxRetries());
            sleeperMs.accept(waitMs);
            beforeRetry.run();
        }
    }

    /** limit 이 지나면 스트림을 닫아 읽던 쪽을 깨우고 IOException 으로 끝낸다 */
    private static final class DeadlineInputStream extends FilterInputStream {
        private volatile boolean expired;
        private final CompletableFuture<Void> killer;

        DeadlineInputStream(InputStream in, Duration limit) {
            super(in);
            this.killer = new CompletableFuture<>();
            killer.completeOnTimeout(null, limit.toMillis(), TimeUnit.MILLISECONDS).thenRun(() -> {
                if (killer.isCancelled()) return;
                expired = true;
                try {
                    in.close();
                } catch (IOException ignored) {
                    // 닫는 중 오류는 읽는 쪽에서 드러남
                }
            });
        }

        @Override
        public int read() throws IOException {
            return check(super.read());
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            return check(super.read(b, off, len));
        }

        /** 닫힌 스트림이 EOF 처럼 보이면 잘린 답을 정상으로 착각하니까 예외로 바꾼다 */
        private int check(int result) throws IOException {
            if (expired) throw new HttpTimeoutException("Gemini 본문 읽기 시간 초과");
            return result;
        }

        @Override
        public void close() throws IOException {
            killer.cancel(false);
            super.close();
        }
    }

    /** 에러 본문의 status 코드(UNAVAILABLE 등 고정 문자열)만 뽑는다. 메시지 본문은 로그에 안 남김 */
    private static String statusOf(String body) {
        Matcher m = ERROR_STATUS.matcher(body);
        return m.find() ? " " + m.group(1) : "";
    }

    static long backoffMs(int attempt) {
        return Math.min(MAX_WAIT_MS, BACKOFF_BASE_MS << Math.min(attempt, 5));
    }

    /** 429 본문의 retryDelay("34s")에 1초 여유. 없으면 60초 */
    static long retryAfterSec(String body) {
        Matcher m = RETRY_DELAY.matcher(body);
        return m.find() ? (long) Math.ceil(Double.parseDouble(m.group(1))) + 1 : 60;
    }

    private static String readLimited(InputStream in) throws IOException {
        try (in) {
            return new String(in.readNBytes(ERROR_BODY_LIMIT), StandardCharsets.UTF_8);
        }
    }
}
