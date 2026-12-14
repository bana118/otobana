import * as THREE from 'three';
import { easeToEnd, findCorrection } from './corrections.js';

// 一般的な等身のMMDモデルの、足の付け根の高さ
const STANDARD_LEG_HEIGHT = 11;

// time以前で最後のキーを二分探索する
function findKey(times, time) {
  let low = 0;
  let high = times.length - 1;
  while (low < high) {
    const middle = (low + high + 1) >> 1;
    if (times[middle] <= time) low = middle;
    else high = middle - 1;
  }
  return low;
}

// MMDの補間曲線（0〜127で表した制御点を持つ3次ベジェ）で、時間の進み具合を値の進み具合に変える
function ease(curves, offset, x) {
  const x1 = curves[offset] / 127;
  const y1 = curves[offset + 4] / 127;
  const x2 = curves[offset + 8] / 127;
  const y2 = curves[offset + 12] / 127;
  if (x1 === y1 && x2 === y2) return x;
  let low = 0;
  let high = 1;
  let t = x;
  for (let i = 0; i < 14; i++) {
    const s = 1 - t;
    if (3 * s * s * t * x1 + 3 * s * t * t * x2 + t * t * t < x) low = t;
    else high = t;
    t = (low + high) / 2;
  }
  const s = 1 - t;
  return 3 * s * s * t * y1 + 3 * s * t * t * y2 + t * t * t;
}

/** VMDの指定時刻の姿勢と表情をモデルに適用する。表情だけのVMDが別にあればfaceで渡す */
export class Motion {
  constructor(mesh, body, face) {
    this.mesh = mesh;
    this.duration = body.duration;
    this.disabledIks = body.disabledIks;
    this.correction = findCorrection(body);
    this.rest = mesh.skeleton.bones.map((bone) => ({ bone, position: bone.position.clone(), quaternion: bone.quaternion.clone() }));

    // 等身の違うモデルで移動量が大きくなりすぎないよう、足の長さの比で縮める
    const leg = mesh.skeleton.getBoneByName('左足');
    const scale = leg ? leg.getWorldPosition(new THREE.Vector3()).y / STANDARD_LEG_HEIGHT : 1;
    this.bones = [];
    for (const [name, track] of body.bones) {
      const rest = this.rest.find(({ bone }) => bone.name === name);
      if (rest) this.bones.push({ rest, track, scale });
    }

    this.morphs = [];
    for (const [name, track] of (face ?? body).morphs) {
      const index = mesh.morphTargetDictionary?.[name];
      if (index !== undefined) this.morphs.push({ index, track });
    }
    this.next = new THREE.Quaternion();
  }

  resetPose() {
    for (const { bone, position, quaternion } of this.rest) {
      bone.position.copy(position);
      bone.quaternion.copy(quaternion);
    }
  }

  apply(time) {
    // IKや付与、物理演算は前のフレームの姿勢に上書きしていくため、毎回元の姿勢に戻してから適用する
    this.resetPose();
    this.applyBones(this.bones, time);
    for (const { index, track: { times, weights } } of this.morphs) {
      const i = findKey(times, time);
      const j = Math.min(i + 1, times.length - 1);
      const x = j > i ? THREE.MathUtils.clamp((time - times[i]) / (times[j] - times[i]), 0, 1) : 0;
      this.mesh.morphTargetInfluences[index] = weights[i] + (weights[j] - weights[i]) * x;
    }
  }

  applyBones(targets, songTime) {
    const time = this.correction ? easeToEnd(songTime, this.correction.endsAt) : songTime;
    for (const { rest: { bone, position }, track, scale } of targets) {
      const { times, positions, rotations, curves } = track;
      const i = findKey(times, time);
      const j = Math.min(i + 1, times.length - 1);
      const x = j > i ? THREE.MathUtils.clamp((time - times[i]) / (times[j] - times[i]), 0, 1) : 0;
      const at = (axis) => {
        const from = positions[i * 3 + axis];
        const to = positions[j * 3 + axis];
        return (from === to ? from : from + (to - from) * ease(curves, j * 16 + axis, x)) * scale;
      };
      bone.position.set(position.x + at(0), position.y + at(1), position.z + at(2));
      bone.quaternion.fromArray(rotations, i * 4);
      if (x > 0) bone.quaternion.slerp(this.next.fromArray(rotations, j * 4), ease(curves, j * 16 + 3, x));
    }
  }

  /** 指定したボーンの、一定間隔ごとのワールド座標での正面の向きと位置を調べる */
  trace(boneName, interval) {
    const bone = this.mesh.skeleton.getBoneByName(boneName);
    if (!bone) return null;
    // 長い曲でも短時間で終わるよう、そのボーンの向きに関わる親だけを動かす
    const chain = new Set();
    for (let current = bone; current?.isBone; current = current.parent) chain.add(current);
    const targets = this.bones.filter(({ rest }) => chain.has(rest.bone));
    const rotation = new THREE.Quaternion();
    const samples = [];
    this.resetPose();
    for (let time = 0; time <= this.duration; time += interval) {
      this.applyBones(targets, time);
      bone.updateWorldMatrix(true, false);
      samples.push({
        direction: new THREE.Vector3(0, 0, 1).applyQuaternion(bone.getWorldQuaternion(rotation)),
        position: bone.getWorldPosition(new THREE.Vector3()),
      });
    }
    this.resetPose();
    return samples;
  }
}
