/** 物理演算で動くボーンを返す */
export function simulatedBones(mesh, rigidBodies) {
  const { bones } = mesh.skeleton;
  return [...new Set(rigidBodies.filter((body) => body.type !== 0 && body.boneIndex >= 0).map((body) => bones[body.boneIndex]))];
}
