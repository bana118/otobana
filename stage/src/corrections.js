/**
 * 配布されているモーションごとの補正。ファイル自体は変更せず、ボーンのキーの数と長さで見分ける。
 * endsAtは演技が終わる時刻で、その姿勢のまま静かに止める
 */
const CORRECTIONS = [
  // 深海少女 歌唱モーション：最後に、収録を終えて歩き出す途中の片足立ちの姿勢が残っている
  { boneFrames: 217077, lastFrame: 6532, endsAt: 214.6 },
];

const SLOWDOWN_SECONDS = 0.7;

export function findCorrection({ boneFrames, lastFrame }) {
  return CORRECTIONS.find((correction) => correction.boneFrames === boneFrames && correction.lastFrame === lastFrame) ?? null;
}

/** 急に止まって見えないよう、endsAtに向かって減速させた時刻を返す */
export function easeToEnd(time, endsAt) {
  const start = endsAt - SLOWDOWN_SECONDS;
  if (time <= start) return time;
  const progress = Math.min((time - start) / (SLOWDOWN_SECONDS * 2), 1);
  return endsAt - SLOWDOWN_SECONDS * (1 - progress) ** 2;
}
