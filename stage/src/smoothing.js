import * as THREE from 'three';

const ARM_BONES = new Set(['左腕', '右腕', '左ひじ', '右ひじ', '左手首', '右手首']);
const SMOOTHING_SECONDS = 0.09;

/**
 * 袖など、腕の先に付いて物理演算で動く部分の揺れをなめらかにする。
 * 軽く小さい剛体なので、手の細かな動きがそのまま伝わって小刻みに震えて見えるため
 */
export class SleeveSmoother {
  constructor(mesh, rigidBodies) {
    const { bones } = mesh.skeleton;
    const simulated = new Set(rigidBodies.filter((body) => body.type !== 0 && body.boneIndex >= 0).map((body) => bones[body.boneIndex]));
    const isOnArm = (bone) => {
      for (let parent = bone.parent; parent?.isBone; parent = parent.parent) {
        if (ARM_BONES.has(parent.name)) return true;
      }
      return false;
    };
    const depth = (bone) => (bone.parent?.isBone ? depth(bone.parent) + 1 : 0);
    this.items = [...simulated].filter(isOnArm)
      .sort((a, b) => depth(a) - depth(b))
      .map((bone) => ({ bone, position: bone.position.clone(), target: new THREE.Quaternion(), smoothed: null }));
    this.parentRotation = new THREE.Quaternion();
  }

  reset() {
    for (const item of this.items) item.smoothed = null;
  }

  update(delta) {
    const ratio = 1 - Math.exp(-delta / SMOOTHING_SECONDS);
    // 親を書き換えると子の向きも変わるため、先に全ての目標の向きを控えておく
    for (const { bone, target } of this.items) bone.getWorldQuaternion(target);
    for (const item of this.items) {
      const { bone, position, target } = item;
      if (item.smoothed) item.smoothed.slerp(target, ratio);
      else item.smoothed = target.clone();
      bone.quaternion.copy(bone.parent.getWorldQuaternion(this.parentRotation).invert()).multiply(item.smoothed);
      bone.position.copy(position);
      bone.updateMatrixWorld(true);
    }
  }
}
