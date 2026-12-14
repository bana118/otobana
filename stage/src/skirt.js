import * as THREE from 'three';

const SKIRT_BONE_NAME = /スカート|ｽｶｰﾄ|skirt/i;
const UNDERWEAR_MATERIAL_NAME = /ぱんつ|パンツ|ﾊﾟﾝﾂ|下着|ショーツ|pants|panty|panties/i;
const MAX_ANGLE = THREE.MathUtils.degToRad(5);

/** 急に向きを変えたときなどに、勢いでスカートがめくれ上がらないよう、物理演算で動く角度に上限を付ける */
export class SkirtLimiter {
  constructor(mesh, rigidBodies) {
    const { bones } = mesh.skeleton;
    const simulated = new Set(rigidBodies.filter((body) => body.type !== 0 && body.boneIndex >= 0).map((body) => bones[body.boneIndex]));
    this.items = [...simulated].filter((bone) => SKIRT_BONE_NAME.test(bone.name))
      .map((bone) => ({ bone, position: bone.position.clone(), quaternion: bone.quaternion.clone() }));
    this.limited = new THREE.Quaternion();
  }

  update() {
    for (const { bone, position, quaternion } of this.items) {
      const angle = quaternion.angleTo(bone.quaternion);
      if (angle < 1e-4) continue;
      // 上限で急に止まって見えないよう、近づくほど動きにくくする
      const ratio = (MAX_ANGLE * Math.tanh(angle / MAX_ANGLE)) / angle;
      bone.quaternion.copy(this.limited.copy(quaternion).slerp(bone.quaternion, ratio));
      bone.position.copy(position);
      bone.updateMatrixWorld(true);
    }
  }
}

/**
 * 腰ごと大きく傾く姿勢では、スカートがめくれなくても下着が見えることがあるため、
 * 下着だけの材質が分かれているモデルでは黒いインナーに見えるようにする
 */
export function coverUnderwear(mesh) {
  // 「パンツ」がズボンを指すモデルの服の色を変えないようにする
  if (!mesh.skeleton.bones.some((bone) => SKIRT_BONE_NAME.test(bone.name))) return;
  for (const material of [mesh.material].flat()) {
    if (!UNDERWEAR_MATERIAL_NAME.test(material.name)) continue;
    material.map = null;
    material.matcap = null;
    material.color.set(0x141414);
    material.emissive?.set(0x000000);
    material.specular?.set(0x000000);
    material.needsUpdate = true;
  }
}
