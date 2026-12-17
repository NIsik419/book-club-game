package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.HttpLibraryClient;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;

/**
 * --library.import=true 일 때 게임 서버 대신 뜨는 최소 컨텍스트: DB + 이 패키지의 테이블만.
 * 웹서버, 시드, 다른 테이블의 스키마 변경 없이 가져오고 끝난다.
 * 일부러 @Configuration 을 붙이지 않았다 (붙이면 게임 서버의 컴포넌트 스캔에 잡힘).
 */
@EnableAutoConfiguration(exclude = {SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class})
@EntityScan(basePackageClasses = LibraryImportApplication.class)
@EnableJpaRepositories(basePackageClasses = LibraryImportApplication.class)
public class LibraryImportApplication {

    /** @return 종료 코드. 0 전부 성공, 1 일부 실패하거나 중간에 멈춤, 2 시작 못 함 */
    public static int run(String[] args) {
        try (ConfigurableApplicationContext ctx = start(args)) {
            Environment env = ctx.getEnvironment();
            String key = env.getProperty("library.api-key", "").strip();
            if (key.isEmpty()) {
                System.out.println("LIBRARY_API_KEY 가 비어 있어요. backend/.env.import 를 확인해요.");
                return 2;
            }
            // 재시도 0: 한 번 센 호출이 실제 요청 한 번이어야 함. 차단기는 끄고 연속 실패는 importer 가 본다
            HttpLibraryClient http = new HttpLibraryClient(
                    env.getProperty("library.base-url", "http://data4library.kr/api"), key,
                    Duration.ofSeconds(10), Duration.ofSeconds(30), 0, Integer.MAX_VALUE, Duration.ZERO);
            LibraryImporter importer = new LibraryImporter(http,
                    ctx.getBean(PopularLoanRepository.class), ctx.getBean(RecommendedRepository.class),
                    ctx.getBean(DetailRepository.class), ctx.getBean(KeywordRepository.class),
                    ctx.getBean(CallCountRepository.class),
                    new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class)),
                    ctx.getBean(JdbcTemplate.class), Clock.systemUTC(),
                    env.getProperty("library.import-max-calls", Integer.class, 450),
                    env.getProperty("library.import-interval", Duration.class, Duration.ofSeconds(1)));
            LibraryImporter.Summary summary = importer.run();
            System.out.println(summary.text());
            return summary.clean() ? 0 : 1;
        } catch (RuntimeException e) {
            // 접속 문자열 등이 섞일 수 있어서 메시지는 찍지 않는다
            System.out.println("가져오기를 시작하지 못했거나 도중에 죽었어요: " + e.getClass().getSimpleName()
                    + " (DB_URL / DB_USERNAME / DB_PASSWORD 확인)");
            return 2;
        }
    }

    static ConfigurableApplicationContext start(String... args) {
        return new SpringApplicationBuilder(LibraryImportApplication.class)
                .web(WebApplicationType.NONE)
                .run(args);
    }
}
