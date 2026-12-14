import * as THREE from 'three';

const INTERVAL = 0.25;
// この秒数よりも短い間の向きの変化は、振り付けとみなして追いかけない
const FOLLOW_SECONDS = 1.2;
// 体の向きが普段からこの角度を超えて変わり始めたら追いかけ始め、次の角度で完全に追いかける
const IGNORE_ANGLE = THREE.MathUtils.degToRad(12);
const FOLLOW_ANGLE = THREE.MathUtils.degToRad(35);

// 前後を均等に見てならすため、動きに遅れずに追いかけられる
function smooth(count, seconds, read) {
  const radius = Math.ceil((seconds * 3) / INTERVAL);
  return Array.from({ length: count }, (_, i) => {
    let total = 0;
    let weightSum = 0;
    for (let j = Math.max(i - radius, 0); j <= Math.min(i + radius, count - 1); j++) {
      const weight = Math.exp(-0.5 * (((j - i) * INTERVAL) / seconds) ** 2);
      total += read(j) * weight;
      weightSum += weight;
    }
    return total / weightSum;
  });
}

const wrapAngle = (angle) => Math.atan2(Math.sin(angle), Math.cos(angle));

/**
 * どの向きからモデルを映すかを決める。斜めを向いて歌うモーションでも普段の顔の向きを正面とし、
 * 途中で別の方へ向き直ったときは、体の向きをゆっくり追いかける
 */
export class Facing {
  static measure(motion) {
    const head = motion.trace('頭', INTERVAL);
    const body = motion.trace('上半身', INTERVAL);
    return head && body ? new Facing(head, body) : null;
  }

  constructor(head, body) {
    const average = (read) => head.reduce((total, sample) => total + read(sample), 0) / head.length;
    const center = { x: average(({ position }) => position.x), z: average(({ position }) => position.z) };
    const base = Math.atan2(average(({ direction }) => direction.x), average(({ direction }) => direction.z));

    // 角度ではなく向きのベクトルで平均し、その場で回る振り付けでカメラまで回らないようにする
    const x = smooth(body.length, FOLLOW_SECONDS, (i) => body[i].direction.x);
    const z = smooth(body.length, FOLLOW_SECONDS, (i) => body[i].direction.z);
    const offsets = x.map((_, i) => wrapAngle(Math.atan2(x[i], z[i]) - base));
    const follows = offsets.map((offset) => THREE.MathUtils.smoothstep(Math.abs(offset), IGNORE_ANGLE, FOLLOW_ANGLE));
    const yaws = offsets.map((offset, i) => offset * follows[i]);
    for (let i = 1; i < yaws.length; i++) yaws[i] = yaws[i - 1] + wrapAngle(yaws[i] - yaws[i - 1]);

    const settle = (read) => smooth(yaws.length, FOLLOW_SECONDS / 2, read);
    this.yaws = settle((i) => base + yaws[i]);
    // 歌いながらの体の揺れは打ち消さないよう、位置も向き直ったときだけ追いかける
    this.xs = settle((i) => THREE.MathUtils.lerp(center.x, head[i].position.x, follows[i]));
    this.zs = settle((i) => THREE.MathUtils.lerp(center.z, head[i].position.z, follows[i]));
  }

  /** カメラと光をまとめたグループを、指定時刻の向きと位置に合わせる */
  applyTo(view, time) {
    const index = THREE.MathUtils.clamp(time / INTERVAL, 0, this.yaws.length - 1);
    const i = Math.floor(index);
    const at = (values) => THREE.MathUtils.lerp(values[i], values[Math.min(i + 1, values.length - 1)], index - i);
    view.rotation.y = at(this.yaws);
    view.position.x = at(this.xs);
    view.position.z = at(this.zs);
  }
}
