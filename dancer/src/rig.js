import * as THREE from 'three';

const FORWARD = new THREE.Vector3(0, 0, 1);
const FINGERS = ['Index', 'Middle', 'Ring', 'Little'];
const clamp = THREE.MathUtils.clamp;

/**
 * 手足の位置から関節の角度を逆算して姿勢を適用する。
 * 座標はすべて「+Zが正面、+Xがキャラクターの左」で扱う
 */
export function createRig(vrm) {
  const node = (name) => vrm.humanoid.getNormalizedBoneNode(name);
  // VRM0の正規化ボーンは-Z向きのため、Y軸まわりに180度回して読み書きする
  const flip = vrm.meta?.metaVersion === '0' ? -1 : 1;
  const convertPosition = (v) => v.set(v.x * flip, v.y, v.z * flip);
  const convertRotation = (q) => q.set(q.x * flip, q.y, q.z * flip, q.w);

  const rest = {};
  const world = {};
  const order = [
    'hips', 'spine', 'chest', 'upperChest', 'neck', 'head',
    ...['left', 'right'].flatMap((s) => ['Shoulder', 'UpperArm', 'LowerArm', 'Hand', 'UpperLeg', 'LowerLeg', 'Foot', 'Toes'].map((b) => s + b)),
  ].filter((name) => node(name));
  for (const name of order) {
    world[name] = { p: new THREE.Vector3(), q: new THREE.Quaternion() };
    const parent = order.find((other) => node(other) === node(name).parent);
    rest[name] = { parent, offset: convertPosition(node(name).position.clone()) };
  }
  // 中間の骨を持たないモデルもあるため、初期姿勢の位置は親から積み上げて求める
  const restPosition = {};
  for (const name of order) {
    const { parent, offset } = rest[name];
    restPosition[name] = offset.clone().add(parent ? restPosition[parent] : new THREE.Vector3());
  }
  const length = (a, b) => restPosition[a].distanceTo(restPosition[b]);
  const armLength = length('leftUpperArm', 'leftLowerArm') + length('leftLowerArm', 'leftHand');
  const legLength = length('leftUpperLeg', 'leftLowerLeg') + length('leftLowerLeg', 'leftFoot');
  const toeLength = restPosition.leftToes ? restPosition.leftToes.z - restPosition.leftFoot.z : legLength * 0.15;
  const chestName = node('upperChest') ? 'upperChest' : 'chest';

  const euler = new THREE.Euler();
  const local = new THREE.Quaternion();

  function setLocal(name, q) {
    if (!world[name]) return;
    const { parent, offset } = rest[name];
    if (parent) {
      world[name].q.copy(world[parent].q).multiply(q);
      world[name].p.copy(offset).applyQuaternion(world[parent].q).add(world[parent].p);
    } else {
      world[name].q.copy(q);
    }
    node(name).quaternion.copy(convertRotation(q.clone()));
  }
  const setEuler = (name, r) => setLocal(name, local.setFromEuler(euler.set(r[0], r[1], r[2])));
  function setWorld(name, q) {
    const parentInverse = world[rest[name].parent].q.clone().invert();
    setLocal(name, parentInverse.multiply(q));
  }

  // 付け根から目標までを2本の骨で結ぶ。poleは関節（肘・膝）を出す向き
  function solve(origin, target, pole, l1, l2) {
    const d = target.clone().sub(origin);
    // 伸びきる直前に関節がはじけるのを防ぐため、わずかに曲げた状態を上限にする
    const distance = clamp(d.length(), Math.abs(l1 - l2) * 1.05, (l1 + l2) * 0.995);
    d.normalize();
    const side = pole.clone().addScaledVector(d, -pole.dot(d)).normalize();
    const cos = clamp((l1 * l1 + distance * distance - l2 * l2) / (2 * l1 * distance), -1, 1);
    const upper = d.clone().multiplyScalar(cos).addScaledVector(side, Math.sqrt(1 - cos * cos));
    const lower = d.clone().multiplyScalar(distance).addScaledVector(upper, -l1).normalize();
    return { d, side, upper, lower };
  }

  const basis = new THREE.Matrix4();
  const fromAxes = (x, y) => new THREE.Quaternion().setFromRotationMatrix(basis.makeBasis(x, y, x.clone().cross(y)));

  function arm(side, pose) {
    const sign = side === 'left' ? 1 : -1;
    setEuler(`${side}Shoulder`, [0, 0, sign * pose[`${side}Shrug`][0]]);
    const upperName = `${side}UpperArm`;
    setLocal(upperName, local.identity());
    const chest = world[chestName];
    const hand = pose[`${side}Hand`];
    const target = new THREE.Vector3(hand[0] * sign, hand[1], hand[2]).multiplyScalar(armLength)
      .add(restPosition[`${side}UpperArm`].clone().sub(restPosition[chestName]))
      .applyQuaternion(chest.q).add(chest.p);
    const elbow = pose[`${side}Elbow`];
    const pole = new THREE.Vector3(elbow[0] * sign, elbow[1], elbow[2]).applyQuaternion(chest.q);
    const r = solve(world[upperName].p, target, pole, length(upperName, `${side}LowerArm`), length(`${side}LowerArm`, `${side}Hand`));
    const hinge = r.d.clone().cross(r.side).multiplyScalar(sign);
    setWorld(upperName, fromAxes(r.upper.clone().multiplyScalar(sign), hinge));
    setWorld(`${side}LowerArm`, fromAxes(r.lower.clone().multiplyScalar(sign), hinge));

    const wrist = pose[`${side}Wrist`];
    // 手首だけがねじれて見えないよう、ひねりは前腕と半分ずつ分担する
    const twist = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), wrist[0] * 0.5);
    setWorld(`${side}LowerArm`, world[`${side}LowerArm`].q.clone().multiply(twist));
    setEuler(`${side}Hand`, [wrist[0] * 0.5, wrist[1] * sign, wrist[2] * sign]);

    const curl = pose[`${side}Curl`][0];
    FINGERS.forEach((finger, i) => {
      const amount = curl * (0.85 + i * 0.1);
      const spread = (1.5 - i) * 0.06 * (1 - Math.min(1, curl));
      ['Proximal', 'Intermediate', 'Distal'].forEach((joint, k) => {
        const n = node(`${side}${finger}${joint}`);
        if (!n) return;
        local.setFromEuler(euler.set(0, k === 0 ? -sign * spread : 0, -sign * amount * [0.8, 1, 0.7][k]));
        n.quaternion.copy(convertRotation(local));
      });
    });
    const thumb = node(`${side}ThumbProximal`);
    if (thumb) thumb.quaternion.copy(convertRotation(local.setFromEuler(euler.set(0, sign * curl * 0.35, 0))));
  }

  function leg(side, pose) {
    const sign = side === 'left' ? 1 : -1;
    const [x, lift, z] = pose[`${side}Foot`];
    const [heel, yaw] = pose[`${side}Heel`];
    setLocal(`${side}UpperLeg`, local.identity());
    const toeSwing = toeLength * (1 - Math.cos(heel));
    const target = restPosition[`${side}Foot`].clone();
    target.x += x * sign * legLength;
    // かかとを上げてもつま先の位置が床から動かないよう、足首を円弧に沿って動かす
    target.y += lift * legLength + toeLength * Math.sin(heel);
    target.z += z * legLength + toeSwing;
    const pole = new THREE.Vector3(Math.sin(yaw) * sign, 0, Math.cos(yaw));
    const r = solve(world[`${side}UpperLeg`].p, target, pole, length(`${side}UpperLeg`, `${side}LowerLeg`), length(`${side}LowerLeg`, `${side}Foot`));
    const hinge = r.side.clone().cross(r.d);
    setWorld(`${side}UpperLeg`, fromAxes(hinge, r.upper.clone().negate()));
    setWorld(`${side}LowerLeg`, fromAxes(hinge, r.lower.clone().negate()));
    setWorld(`${side}Foot`, new THREE.Quaternion().setFromEuler(euler.set(heel, yaw * sign, 0, 'YXZ')));
    euler.order = 'XYZ';
    if (world[`${side}Toes`]) setEuler(`${side}Toes`, [-heel * 0.8, 0, 0]);
  }

  return {
    apply(pose) {
      const [x, y, z] = pose.hips;
      world.hips.p.copy(restPosition.hips).add(new THREE.Vector3(x, y, z).multiplyScalar(legLength));
      node('hips').position.copy(convertPosition(world.hips.p.clone()));
      setEuler('hips', pose.hipsRot);
      setEuler('spine', pose.spine);
      setEuler('chest', pose.chest);
      setLocal('upperChest', local.identity());
      setEuler('neck', pose.head.map((v) => v * 0.4));
      setEuler('head', pose.head.map((v) => v * 0.6));
      for (const side of ['left', 'right']) {
        arm(side, pose);
        leg(side, pose);
      }
    },
  };
}
