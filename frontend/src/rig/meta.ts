/**
 * 라이브 리그가 있는 부원. 여기 없는 부원은 지금처럼 스탠딩 그림으로 나옴.
 * 새 부원을 넣으려면 tools/rig/export_rig.py 로 rig 폴더를 만들고 여기에 한 줄 추가.
 * pixi.js 의존성이 없는 가벼운 메타 모듈 (로비 초기 번들 분리용).
 */
export const RIGGED: Record<string, { url: string; poseLines?: Record<string, string> }> = {
  chaerin: {
    url: `${import.meta.env.BASE_URL}assets/heroines/chaerin/rig/rig.json`,
    // 크게 볼 때 그녀를 누르면 포즈가 바뀌면서 나오는 대사 (임시 대사, 대본 나오면 교체)
    poseLines: {
      chin: '흐음… 오늘은 무슨 책 들고 왔어?',
      point: '범인은… 바로 너! 책 읽다 말고 딴생각했지?',
    },
  },
}

export function hasRig(code: string): boolean {
  return code in RIGGED
}
