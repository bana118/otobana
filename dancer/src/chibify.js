import * as THREE from 'three';

const TAIL_PATTERN = /twin.?tail/i;

/**
 * 骨の拡大縮小で等身を下げてちびキャラ風にする。
 * head: 頭の最終的な倍率, body: 体全体の倍率, legs: 脚だけ追加で縮める倍率
 * tails: ツインテールの長さの倍率（頭の拡大で体より長くなりすぎるのを抑える）
 * 戻り値は足元を原点に合わせた後のモデルの高さ
 */
export function chibify(vrm, { head, body, legs, tails }) {
  const raw = (name) => vrm.humanoid.getRawBoneNode(name);

  raw('hips')?.scale.setScalar(body);
  raw('leftUpperLeg')?.scale.setScalar(legs);
  raw('rightUpperLeg')?.scale.setScalar(legs);
  const headNode = raw('head');
  headNode?.scale.setScalar(head / body);
  headNode?.traverse((node) => {
    if (TAIL_PATTERN.test(node.name) && !TAIL_PATTERN.test(node.parent?.name ?? '')) {
      node.scale.setScalar(tails);
    }
  });

  vrm.scene.updateMatrixWorld(true);
  scaleSpringBones(vrm);

  const box = skinnedBounds(vrm.scene);
  vrm.scene.position.y -= box.min.y;
  vrm.scene.updateMatrixWorld(true);
  vrm.springBoneManager?.setInitState();
  return box.max.y - box.min.y;
}

// 髪などの揺れものは当たり判定の半径が拡大縮小に追従しないため、骨の倍率に合わせて補正する
function scaleSpringBones(vrm) {
  const manager = vrm.springBoneManager;
  if (!manager) return;
  const scale = new THREE.Vector3();
  for (const collider of manager.colliders) {
    collider.getWorldScale(scale);
    if (collider.shape.radius != null) collider.shape.radius *= scale.x;
  }
  for (const joint of manager.joints) {
    joint.bone.getWorldScale(scale);
    joint.settings.hitRadius *= scale.x;
  }
}

function skinnedBounds(root) {
  const box = new THREE.Box3();
  const meshBox = new THREE.Box3();
  root.traverse((o) => {
    if (!o.isMesh) return;
    if (o.isSkinnedMesh) {
      o.skeleton.update();
      o.computeBoundingBox();
      meshBox.copy(o.boundingBox).applyMatrix4(o.matrixWorld);
    } else {
      o.geometry.computeBoundingBox();
      meshBox.copy(o.geometry.boundingBox).applyMatrix4(o.matrixWorld);
    }
    box.union(meshBox);
  });
  return box;
}
