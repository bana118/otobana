const { PI, sin, cos, max } = Math;

const smooth = (t) => {
  const x = Math.min(1, max(0, t));
  return x * x * x * (x * (x * 6 - 15) + 10);
};
const mix = (a, b, t) => a + (b - a) * t;

/** 2拍で左右を1往復する揺れ。+1でキャラクターの左に寄る */
const swing = (b) => sin(PI * b);
/** 拍の頭で最も沈む。少し鋭くして弾みを出す */
const bounce = (b) => (0.5 + 0.5 * cos(2 * PI * b)) ** 1.4;

/**
 * 全ての技の土台。腰から胸、頭へと動きを少しずつ遅らせて伝え、体が一枚板に見えないようにする。
 * 手の位置は肩からの相対位置（腕の長さを1とし、xは外側が正）
 */
export function groove(b, amp, { width = 1, steps = 1 } = {}) {
  const hip = swing(b) * amp * width;
  const chest = swing(b - 0.12) * amp * width;
  const head = swing(b - 0.25) * amp * width;
  const dip = bounce(b) * amp;
  const toLeft = max(0, swing(b)) ** 1.5 * steps;
  const toRight = max(0, -swing(b)) ** 1.5 * steps;
  return {
    hips: [0.075 * hip, -0.018 - 0.032 * dip, 0],
    hipsRot: [0.03 * dip, 0.1 * hip, 0.075 * hip],
    spine: [0.03 * dip, -0.04 * chest, -0.06 * chest],
    chest: [-0.04 + 0.03 * bounce(b - 0.1) * amp, -0.1 * chest, -0.06 * chest],
    head: [0.05 * bounce(b - 0.2) * amp, 0.07 * head, 0.13 * head],
    // 体重が乗っていない側のかかとを上げ、膝を内側に入れる
    leftFoot: [-0.02, 0, 0],
    rightFoot: [-0.02, 0, 0],
    leftHeel: [0.55 * toRight * amp, 0.1 - 0.22 * toRight],
    rightHeel: [0.55 * toLeft * amp, 0.1 - 0.22 * toLeft],
    leftHand: [0.28, -0.82, 0.12],
    rightHand: [0.28, -0.82, 0.12],
    leftElbow: [0.6, -0.2, -0.8],
    rightElbow: [0.6, -0.2, -0.8],
    leftWrist: [0, 0, 0.25],
    rightWrist: [0, 0, 0.25],
    leftShrug: [0.05 * dip],
    rightShrug: [0.05 * dip],
    leftCurl: [0.3],
    rightCurl: [0.3],
    smile: [0],
    joy: [0],
    mouth: [0],
  };
}

export function idle(t) {
  const breath = sin(t * 1.7);
  const drift = sin(t * 0.55);
  const pose = groove(0.5, 0, { steps: 0 });
  return {
    ...pose,
    hips: [0.018 * drift, -0.012 + 0.002 * breath, 0],
    hipsRot: [0, 0.03 * drift, 0.02 * drift],
    chest: [-0.03 - 0.015 * breath, 0, -0.02 * drift],
    head: [0.02 + 0.012 * sin(t * 1.7 - 0.6), 0.08 * sin(t * 0.43), 0.05 * sin(t * 0.55 - 0.7)],
    // 体の前で手を軽く重ねる
    leftHand: [-0.1, -0.7, 0.36],
    rightHand: [-0.1, -0.72, 0.38],
    leftElbow: [1, -0.2, -0.5],
    rightElbow: [1, -0.2, -0.5],
    leftShrug: [0.02 * breath],
    rightShrug: [0.02 * breath],
  };
}

// 肘を曲げ、左右に揺れながら腕を軽く振る
function stepSway(b, amp) {
  const arms = swing(b - 0.18) * amp;
  const lift = bounce(b - 0.15) * amp;
  return {
    ...groove(b, amp, { width: 1.15 }),
    leftHand: [0.2 + 0.1 * arms, -0.42 + 0.06 * lift, 0.45 + 0.16 * arms],
    rightHand: [0.2 - 0.1 * arms, -0.42 + 0.06 * lift, 0.45 - 0.16 * arms],
    leftElbow: [0.8, -0.7, -0.5],
    rightElbow: [0.8, -0.7, -0.5],
    leftWrist: [0.2, 0.1, 0.25 * swing(b - 0.35)],
    rightWrist: [0.2, 0.1, -0.25 * swing(b - 0.35)],
    leftCurl: [0.55],
    rightCurl: [0.55],
  };
}

// 両手を軽く握って頬の横に寄せ、首をかしげる
function cheekFists(b, amp, local) {
  const pose = groove(b, amp, { width: 0.85 });
  const tilt = swing(b / 2 - 0.1) * amp;
  const pop = bounce(b - 0.08) * amp;
  return {
    ...pose,
    head: [0.04 + pose.head[0], 0.06 * tilt, 0.17 * tilt],
    leftHand: [0.12, -0.08 + 0.05 * pop + 0.04 * tilt, 0.36],
    rightHand: [0.12, -0.08 + 0.05 * pop - 0.04 * tilt, 0.36],
    leftElbow: [0.55, -1, 0.1],
    rightElbow: [0.55, -1, 0.1],
    leftWrist: [0.9, 0, 0.1 + 0.2 * pop],
    rightWrist: [0.9, 0, 0.1 + 0.2 * pop],
    leftShrug: [0.12 + 0.06 * pop],
    rightShrug: [0.12 + 0.06 * pop],
    leftCurl: [1.25],
    rightCurl: [1.25],
    smile: [smooth(local - 4.5) * smooth(7.6 - local)],
    mouth: [0.35],
  };
}

// 片手を高く上げて振り、もう片方は腰に添える。途中で手を替える
function waveHigh(b, amp, local) {
  const toRight = smooth((local - 3.2) / 1.5);
  const raised = (k) => {
    const w = sin(PI * (b - 0.2)) * amp;
    return {
      // 上げ下げの途中で手が顔を横切らないよう、外側にふくらませる
      hand: [mix(0.14, 0.34 + 0.16 * w, k) + 1.3 * k * (1 - k), mix(-0.5, 0.84, k), mix(0.02, 0.2, k) + 0.25 * k * (1 - k)],
      elbow: [1, mix(0, -0.35, k), mix(-0.6, -0.1, k)],
      wrist: [mix(0, 0.9, k), 0, mix(-0.5, 0.3 * sin(PI * (b - 0.45)), k)],
      curl: [mix(0.7, 0.12, k)],
      shrug: [mix(0.02, 0.22, k)],
    };
  };
  const left = raised(1 - toRight);
  const right = raised(toRight);
  return {
    ...groove(b, amp),
    leftHand: left.hand, rightHand: right.hand,
    leftElbow: left.elbow, rightElbow: right.elbow,
    leftWrist: left.wrist, rightWrist: right.wrist,
    leftCurl: left.curl, rightCurl: right.curl,
    leftShrug: left.shrug, rightShrug: right.shrug,
    mouth: [0.5],
  };
}

// 2拍に1回、体をひねりながら左右交互の高さで手を叩く
function sideClap(b, amp) {
  const pose = groove(b, amp);
  const open = (0.5 + 0.5 * cos(PI * b)) ** 0.8;
  const side = sin((PI / 2) * (b + 0.5));
  const height = -0.2 + 0.1 * side;
  return {
    ...pose,
    chest: [pose.chest[0], pose.chest[1] + 0.2 * side * amp, pose.chest[2]],
    head: [pose.head[0], 0.1 * side, pose.head[2]],
    // 手のひら同士が合う位置は肩幅の分だけ内側になる
    leftHand: [mix(-0.08, 0.26, open), height - 0.12 * open, mix(0.62, 0.5, open)],
    rightHand: [mix(-0.08, 0.26, open), height - 0.12 * open, mix(0.62, 0.5, open)],
    leftElbow: [0.9, -0.8, 0],
    rightElbow: [0.9, -0.8, 0],
    leftWrist: [1.3, 0.1, 0],
    rightWrist: [1.3, 0.1, 0],
    leftCurl: [0.12],
    rightCurl: [0.12],
    mouth: [0.3],
  };
}

// 胸の前から片手ずつ外へ差し出し、顔もその手を追う
function offerHands(b, amp, local) {
  const pose = groove(b, amp, { width: 0.9 });
  const side = sin((PI / 2) * (b - 0.1));
  const reach = (k) => smooth(k * 1.3);
  const l = reach(max(0, side));
  const r = reach(max(0, -side));
  const hand = (k) => [mix(-0.12, 0.62, k), mix(-0.3, 0.06, k), mix(0.42, 0.55, k)];
  return {
    ...pose,
    chest: [pose.chest[0], pose.chest[1] + 0.14 * side * amp, pose.chest[2]],
    head: [pose.head[0], 0.2 * side, pose.head[2] * 0.7 - 0.06 * side],
    leftHand: hand(l),
    rightHand: hand(r),
    leftElbow: [0.8, -0.9, -0.1],
    rightElbow: [0.8, -0.9, -0.1],
    leftWrist: [mix(0.3, 1.7, l), 0, mix(0, 0.2, l)],
    rightWrist: [mix(0.3, 1.7, r), 0, mix(0, 0.2, r)],
    leftCurl: [mix(0.45, 0.15, l)],
    rightCurl: [mix(0.45, 0.15, r)],
    smile: [smooth(local - 5) * smooth(7.6 - local)],
    mouth: [0.4],
  };
}

// ここからペンライトを持つ踊り
const GRIP = { leftCurl: [1.35], rightCurl: [1.35] };

// 両手のペンライトをそろえて、頭上に大きな弧を描く
function lightArc(b, amp) {
  const s = swing(b / 2 - 0.1) * amp;
  return {
    ...groove(b, amp), ...GRIP,
    leftHand: [0.44 + 0.22 * s, 0.62 - 0.12 * s * s, 0.24],
    rightHand: [0.44 - 0.22 * s, 0.62 - 0.12 * s * s, 0.24],
    leftElbow: [1, -0.5, 0], rightElbow: [1, -0.5, 0],
    leftWrist: [1.5, 0, -0.3 * s], rightWrist: [1.5, 0, 0.3 * s],
    leftShrug: [0.15], rightShrug: [0.15],
    mouth: [0.4],
  };
}

// 左右のペンライトを1拍ずつ交互に突き上げる
function lightPump(b, amp) {
  const up = (k) => (0.5 + 0.5 * cos(PI * (b - k))) ** 1.3;
  const hand = (k) => [mix(0.24, 0.3, k) + 0.9 * k * (1 - k), mix(-0.26, 0.76 * amp, k), mix(0.42, 0.22, k)];
  const l = up(0);
  const r = up(1);
  return {
    ...groove(b, amp), ...GRIP,
    leftHand: hand(l), rightHand: hand(r),
    leftElbow: [1, -0.7, 0], rightElbow: [1, -0.7, 0],
    leftWrist: [1.5, 0, 0], rightWrist: [1.5, 0, 0],
    leftShrug: [0.16 * l], rightShrug: [0.16 * r],
    mouth: [0.5],
  };
}

// 体の両脇で、外回りの大きな円を描く
function lightCircle(b, amp) {
  const a = (PI * b) / 2;
  const hand = [0.6 + 0.18 * sin(a) * amp, 0.12 + 0.42 * cos(a) * amp, 0.3];
  return {
    ...groove(b, amp, { width: 0.8 }), ...GRIP,
    leftHand: hand, rightHand: hand,
    leftElbow: [0.9, -0.7, -0.2], rightElbow: [0.9, -0.7, -0.2],
    leftWrist: [1.5, 0, 0], rightWrist: [1.5, 0, 0],
    mouth: [0.3],
  };
}

// 胸の前で交差させてから、4拍ごとに頭上へ大きく開く
function lightBurst(b, amp, local) {
  const phase = ((local % 4) + 4) % 4;
  const open = smooth((phase - 1.2) / 0.9) * (1 - smooth((phase - 3.1) / 0.9));
  const hand = [mix(-0.02, 0.58, open) + 1.2 * open * (1 - open), mix(-0.12, 0.62 * amp, open), mix(0.46, 0.2, open) + 0.2 * open * (1 - open)];
  return {
    ...groove(b, amp, { width: mix(1, 0.6, open) }), ...GRIP,
    leftHand: hand, rightHand: hand,
    leftElbow: [1, -0.7, 0], rightElbow: [1, -0.7, 0],
    leftWrist: [1.5, 0, 0], rightWrist: [1.5, 0, 0],
    leftShrug: [0.18 * open], rightShrug: [0.18 * open],
    joy: [smooth((local - 1.2) * 2) * smooth((7.4 - local) * 2)],
  };
}

// 引数は (通算の拍, 動きの大きさ, 技の中の拍)。切り替わりの手前では技の中の拍が負になる
export const DANCES = {
  groove: [stepSway, cheekFists, waveHigh, stepSway, offerHands, sideClap],
  penlight: [lightArc, lightPump, lightCircle, lightBurst],
};

export function blend(a, b, t) {
  if (t <= 0) return a;
  if (t >= 1) return b;
  const out = {};
  for (const key in a) out[key] = a[key].map((v, i) => mix(v, b[key][i], t));
  return out;
}

export { smooth };
