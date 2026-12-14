import * as THREE from 'three';

const LENGTH = 0.24;

/** 両手に持つペンライト。色は左右で変え、拍に合わせて明るさを変える */
export function createPenlights(vrm) {
  const flip = vrm.meta?.metaVersion === '0' ? -1 : 1;
  const lights = ['left', 'right'].map((side) => {
    const sign = side === 'left' ? 1 : -1;
    const group = new THREE.Group();
    const part = (radius, length, y, material) => {
      const mesh = new THREE.Mesh(new THREE.CapsuleGeometry(radius, length, 6, 14), material);
      mesh.position.y = y;
      mesh.frustumCulled = false;
      group.add(mesh);
      return mesh;
    };
    part(0.011, 0.09, 0, new THREE.MeshBasicMaterial({ color: 0x2b2f3a }));
    const core = part(0.0125, LENGTH, 0.06 + LENGTH / 2, new THREE.MeshBasicMaterial());
    const halos = [0.024, 0.04].map((radius) => part(radius, LENGTH, 0.06 + LENGTH / 2, new THREE.MeshBasicMaterial({
      transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    })));

    // 親指側へまっすぐ出すと腕を上げたときに顔と重なるため、腕の延長線に近い向きに傾ける
    const direction = new THREE.Vector3(0.9 * sign * flip, 0, 0.44 * flip).normalize();
    group.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), direction);
    group.position.set(0.065 * sign * flip, -0.024, 0.01 * flip);
    group.visible = false;
    vrm.humanoid.getNormalizedBoneNode(`${side}Hand`)?.add(group);
    return { group, core, halos };
  });

  return {
    update(visibility, beat) {
      const pulse = (0.5 + 0.5 * Math.cos(2 * Math.PI * beat)) ** 2;
      lights.forEach(({ group, core, halos }, i) => {
        group.visible = visibility > 0.02;
        group.scale.setScalar(Math.max(0.001, visibility));
        const hue = (beat / 32 + i * 0.45) % 1;
        core.material.color.setHSL(hue, 1, 0.6 + 0.05 * pulse);
        halos.forEach((halo, k) => {
          halo.material.color.setHSL(hue, 1, 0.55);
          halo.material.opacity = [0.5, 0.22][k] * (0.6 + 0.4 * pulse);
        });
      });
    },
  };
}
