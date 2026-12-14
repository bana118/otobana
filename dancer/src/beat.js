/** 低音の立ち上がりから拍を推定し、位相を合わせ続ける */
export function createBeatTracker() {
  let position = 0;
  let interval = 0.5;
  let average = 0;
  let previous = 0;
  let sinceOnset = 1;
  let correction = 0;

  return {
    /** 開始からの拍数（小数部が拍の中の位置） */
    get position() { return position; },
    update(dt, bass) {
      sinceOnset += dt;
      average += (bass - average) * Math.min(1, dt * 2);
      const rising = bass - previous;
      previous = bass;
      if (bass > average * 1.25 + 0.04 && rising > 0.02 && sinceOnset > 0.28) {
        if (sinceOnset < 1.1) {
          // 倍・半分のテンポを許容しつつ間隔を平均化する
          let measured = sinceOnset;
          while (measured < interval * 0.7) measured *= 2;
          while (measured > interval * 1.5) measured /= 2;
          interval += (Math.min(0.85, Math.max(0.36, measured)) - interval) * 0.15;
        }
        sinceOnset = 0;
        const phase = position - Math.floor(position);
        correction = -(phase > 0.5 ? phase - 1 : phase) * 0.5;
      }
      // ずれを一度に直すと体が飛ぶため、速さを少しだけ変えて追いつかせる
      const limit = (dt / interval) * 0.35;
      const step = Math.min(limit, Math.max(-limit, correction));
      correction -= step;
      position += dt / interval + step;
    },
  };
}
