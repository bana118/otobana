import * as THREE from 'three';

/** 足元が原点に来るようにモデルを置き、モデルの高さを返す */
export function placeOnGround(vrm) {
  vrm.scene.updateMatrixWorld(true);
  const box = skinnedBounds(vrm.scene);
  vrm.scene.position.y -= box.min.y;
  vrm.scene.updateMatrixWorld(true);
  vrm.springBoneManager?.setInitState();
  return box.max.y - box.min.y;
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
