const TAU = Math.PI * 2;

// 正規化ボーンでは、左腕はZ回転が正で下がり、Y回転が負で前に出る（右腕は逆）

/** 拍に合わせて手続き的に体を動かすダンス */
export function createDance(vrm) {
  const bone = (name) => vrm.humanoid.getNormalizedBoneNode(name);
  const bones = {};
  for (const name of [
    'hips', 'spine', 'chest', 'neck', 'head',
    'leftUpperArm', 'leftLowerArm', 'rightUpperArm', 'rightLowerArm',
    'leftUpperLeg', 'leftLowerLeg', 'rightUpperLeg', 'rightLowerLeg',
    'leftFoot', 'rightFoot',
  ]) {
    bones[name] = bone(name);
  }
  const baseHipsY = bones.hips.position.y;

  const beat = createBeatTracker();
  let time = 0;
  let activity = 0;
  let energy = 0;
  let blinkTimer = 2;

  function apply(phase, beatIndex, amp, act) {
    const moveIndex = Math.floor(beatIndex / 8) % MOVES.length;
    const local = (beatIndex % 8) + phase;
    // 技の切り替わり直後は前の技から滑らかに移る
    const fade = Math.min(1, local / 0.75);
    const prev = MOVES[(moveIndex + MOVES.length - 1) % MOVES.length];
    const next = MOVES[moveIndex];
    const a = prev(phase, beatIndex, amp);
    const b = next(phase, beatIndex, amp);
    const idle = idlePose(time);

    for (const name in bones) {
      const node = bones[name];
      if (!node) continue;
      const pa = a[name] ?? ZERO;
      const pb = b[name] ?? ZERO;
      const pi = idle[name] ?? ZERO;
      const x = mix(pi[0], mix(pa[0], pb[0], fade), act);
      const y = mix(pi[1], mix(pa[1], pb[1], fade), act);
      const z = mix(pi[2], mix(pa[2], pb[2], fade), act);
      node.rotation.set(x, y, z);
    }
    const dip = mix(idle.dip ?? 0, mix(a.dip ?? 0, b.dip ?? 0, fade), act);
    bones.hips.position.y = baseHipsY - dip;
    const sway = mix(0, mix(a.shift ?? 0, b.shift ?? 0, fade), act);
    bones.hips.position.x = sway;
  }

  function updateFace(dt, act) {
    const em = vrm.expressionManager;
    if (!em) return;
    blinkTimer -= dt;
    let blink = 0;
    if (blinkTimer < 0.15) blink = Math.sin(Math.max(0, blinkTimer) / 0.15 * Math.PI);
    if (blinkTimer < 0) blinkTimer = 2 + Math.random() * 3;
    em.setValue('blink', blink);
    em.setValue('happy', 0.35 * act);
  }

  return {
    update(dt, audio) {
      time += dt;
      energy += ((audio.playing ? audio.energy : 0) - energy) * Math.min(1, dt * 4);
      const target = audio.playing ? 1 : 0;
      activity += (target - activity) * Math.min(1, dt * 1.5);
      beat.update(dt, audio.playing ? audio.bass : 0);
      const amp = 0.6 + Math.min(1, energy * 2.5) * 0.6;
      apply(beat.phase, beat.index, amp, activity);
      updateFace(dt, activity);
    },
    seek(beatPosition, amp = 1) {
      time = beatPosition * 0.5;
      apply(beatPosition % 1, Math.floor(beatPosition), amp, 1);
    },
  };
}

const ZERO = [0, 0, 0];
const mix = (a, b, t) => a + (b - a) * t;

// 拍の頭で沈み込む量（0〜1）
const dipCurve = (p) => 0.5 + 0.5 * Math.cos(TAU * p);

function legsForDip(d, out) {
  out.leftUpperLeg = [-0.35 * d, 0, 0];
  out.rightUpperLeg = [-0.35 * d, 0, 0];
  out.leftLowerLeg = [0.7 * d, 0, 0];
  out.rightLowerLeg = [0.7 * d, 0, 0];
  out.leftFoot = [-0.35 * d, 0, 0];
  out.rightFoot = [-0.35 * d, 0, 0];
  out.dip = 0.035 * d;
  return out;
}

function idlePose(t) {
  const breath = Math.sin(t * 2.2) * 0.5 + 0.5;
  return {
    spine: [0.02 * breath, 0, 0],
    head: [0, Math.sin(t * 0.7) * 0.08, Math.sin(t * 0.9) * 0.04],
    leftUpperArm: [0, 0, 1.25],
    rightUpperArm: [0, 0, -1.25],
    leftLowerArm: [0, -0.2, 0],
    rightLowerArm: [0, 0.2, 0],
    dip: 0.004 * breath,
  };
}

// 左右に揺れながら腕を振る
function sway(p, n, amp) {
  const side = n % 2 === 0 ? 1 : -1;
  const s = Math.sin(Math.PI * p) * side;
  const out = legsForDip(dipCurve(p) * amp, {});
  out.hips = [0, 0, 0.1 * s * amp];
  out.spine = [0, 0, -0.12 * s * amp];
  out.chest = [0, 0.1 * s * amp, 0];
  out.head = [0.05, 0, 0.18 * s * amp];
  out.leftUpperArm = [0.4 * s * amp, 0, 1.15];
  out.rightUpperArm = [-0.4 * s * amp, 0, -1.15];
  out.leftLowerArm = [0, -0.6, 0];
  out.rightLowerArm = [0, 0.6, 0];
  out.shift = 0.03 * s * amp;
  return out;
}

// 両手を上げて左右に振る
function wave(p, n, amp) {
  const side = n % 2 === 0 ? 1 : -1;
  const s = Math.sin(Math.PI * p) * side;
  const out = legsForDip(dipCurve(p) * amp * 0.7, {});
  out.hips = [0, 0, 0.08 * s * amp];
  out.spine = [0, 0, 0.1 * s * amp];
  out.head = [-0.08, 0, 0.12 * s * amp];
  out.leftUpperArm = [0, 0, -(0.9 + 0.25 * s * amp)];
  out.rightUpperArm = [0, 0, 0.9 + 0.25 * s * amp];
  out.leftLowerArm = [0, 0, -(0.5 + 0.3 * s)];
  out.rightLowerArm = [0, 0, 0.5 + 0.3 * s];
  return out;
}

// 拍ごとに胸の前で手を叩く
function clap(p, n, amp) {
  const close = Math.pow(dipCurve(p), 3);
  const out = legsForDip(dipCurve(p) * amp, {});
  out.spine = [0.08 * close, 0, 0];
  out.head = [0.12 * close, 0, Math.sin(Math.PI * (n + p)) * 0.1];
  out.leftUpperArm = [0, -0.9 - 0.35 * close, 0.6];
  out.rightUpperArm = [0, 0.9 + 0.35 * close, -0.6];
  out.leftLowerArm = [0, -1.0 - 0.3 * close, 0];
  out.rightLowerArm = [0, 1.0 + 0.3 * close, 0];
  return out;
}

// 片手を突き上げて跳ねる
function cheer(p, n, amp) {
  const up = dipCurve(p);
  const out = legsForDip(up * amp, {});
  out.spine = [0, 0, -0.08];
  out.head = [-0.1 * up, 0.15, 0.05];
  out.rightUpperArm = [0, 0, 1.2 + 0.2 * up * amp];
  out.rightLowerArm = [0, 0, 0.2];
  out.leftUpperArm = [0, -0.4, 0.9];
  out.leftLowerArm = [0, -1.6, 0];
  out.shift = 0;
  return out;
}

const MOVES = [sway, wave, sway, clap, sway, cheer];

/** 低音の立ち上がりから拍を推定し、位相を合わせ続ける */
function createBeatTracker() {
  let phase = 0;
  let index = 0;
  let interval = 0.5;
  let average = 0;
  let previous = 0;
  let sinceOnset = 1;

  return {
    get phase() { return phase; },
    get index() { return index; },
    update(dt, bass) {
      sinceOnset += dt;
      average += (bass - average) * Math.min(1, dt * 2);
      const rising = bass - previous;
      previous = bass;
      if (bass > average * 1.25 + 0.04 && rising > 0.02 && sinceOnset > 0.28) {
        if (sinceOnset < 1.1) {
          // 倍・半分のテンポを許容しつつ間隔を平均化する
          let measured = sinceOnset;
          while (measured < interval * 0.7) measured *= 2;
          while (measured > interval * 1.5) measured /= 2;
          interval += (Math.min(1, Math.max(0.33, measured)) - interval) * 0.25;
        }
        sinceOnset = 0;
        const error = phase > 0.5 ? phase - 1 : phase;
        phase -= error * 0.5;
      }
      phase += dt / interval;
      while (phase >= 1) { phase -= 1; index += 1; }
      while (phase < 0) { phase += 1; index -= 1; }
    },
  };
}
