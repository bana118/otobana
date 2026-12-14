import { createBeatTracker } from './beat.js';
import { createFace } from './face.js';
import { DANCES, blend, idle, smooth } from './moves.js';
import { createPenlights } from './penlights.js';
import { createRig } from './rig.js';

const MOVE_BEATS = 8;
const TRANSITION_BEATS = 1.5;

/** 拍に合わせて手続き的に体を動かすダンス */
export function createDance(vrm, camera, initialStyle) {
  const rig = createRig(vrm);
  const face = createFace(vrm, camera);
  const penlights = createPenlights(vrm);
  const beat = createBeatTracker();
  let style = DANCES[initialStyle] ? initialStyle : 'groove';
  let previousStyle = style;
  let styleFade = 1;
  let time = 0;
  let activity = 0;
  let energy = 0;

  function dancePose(name, position, amp) {
    const MOVES = DANCES[name];
    const index = Math.floor(position / MOVE_BEATS);
    const local = position - index * MOVE_BEATS;
    const current = MOVES[index % MOVES.length](position, amp, local);
    const left = MOVE_BEATS - local;
    if (left >= TRANSITION_BEATS) return current;
    // 次の技の1拍目にちょうど形が決まるよう、手前から移り始める
    const next = MOVES[(index + 1) % MOVES.length](position, amp, -left);
    return { ...blend(current, next, smooth(1 - left / TRANSITION_BEATS)), smile: current.smile, joy: current.joy };
  }

  const penlightAmount = () => (style === 'penlight' ? styleFade : previousStyle === 'penlight' ? 1 - styleFade : 0);

  return {
    setStyle(name) {
      if (!DANCES[name] || name === style) return;
      previousStyle = style;
      style = name;
      styleFade = 0;
    },
    update(dt, audio) {
      time += dt;
      styleFade = Math.min(1, styleFade + dt / 0.8);
      energy += ((audio.playing ? audio.energy : 0) - energy) * Math.min(1, dt * 1.2);
      activity = Math.min(1, Math.max(0, activity + (audio.playing ? dt : -dt) / 0.9));
      beat.update(dt, audio.playing ? audio.bass : 0);
      const amp = 0.75 + Math.min(1, energy * 1.8) * 0.4;
      const dancing = blend(dancePose(previousStyle, beat.position, amp), dancePose(style, beat.position, amp), smooth(styleFade));
      const pose = blend(idle(time), dancing, smooth(activity));
      rig.apply(pose);
      penlights.update(smooth(penlightAmount()) * smooth(activity), beat.position);
      face.update(dt, pose, { beat: beat.position, playing: audio.playing });
    },
    seek(position, amp = 1) {
      const pose = position < 0 ? idle(-position) : dancePose(style, position, amp);
      rig.apply(pose);
      penlights.update(position < 0 ? 0 : penlightAmount(), position);
      for (let i = 0; i < 30; i++) face.update(1 / 60, pose, { beat: position, playing: position >= 0 });
    },
  };
}
