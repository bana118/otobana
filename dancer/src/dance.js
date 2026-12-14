import { createBeatTracker } from './beat.js';
import { createFace } from './face.js';
import { MOVES, blend, idle, smooth } from './moves.js';
import { createRig } from './rig.js';

const MOVE_BEATS = 8;
const TRANSITION_BEATS = 1.5;

/** 拍に合わせて手続き的に体を動かすダンス */
export function createDance(vrm, camera) {
  const rig = createRig(vrm);
  const face = createFace(vrm, camera);
  const beat = createBeatTracker();
  let time = 0;
  let activity = 0;
  let energy = 0;

  function dancePose(position, amp) {
    const index = Math.floor(position / MOVE_BEATS);
    const local = position - index * MOVE_BEATS;
    const current = MOVES[index % MOVES.length](position, amp, local);
    const left = MOVE_BEATS - local;
    if (left >= TRANSITION_BEATS) return current;
    // 次の技の1拍目にちょうど形が決まるよう、手前から移り始める
    const next = MOVES[(index + 1) % MOVES.length](position, amp, -left);
    return { ...blend(current, next, smooth(1 - left / TRANSITION_BEATS)), smile: current.smile };
  }

  return {
    update(dt, audio) {
      time += dt;
      energy += ((audio.playing ? audio.energy : 0) - energy) * Math.min(1, dt * 1.2);
      activity = Math.min(1, Math.max(0, activity + (audio.playing ? dt : -dt) / 0.9));
      beat.update(dt, audio.playing ? audio.bass : 0);
      const amp = 0.75 + Math.min(1, energy * 1.8) * 0.4;
      const pose = blend(idle(time), dancePose(beat.position, amp), smooth(activity));
      rig.apply(pose);
      face.update(dt, pose, { beat: beat.position, playing: audio.playing });
    },
    seek(position, amp = 1) {
      const pose = position < 0 ? idle(-position) : dancePose(position, amp);
      rig.apply(pose);
      for (let i = 0; i < 30; i++) face.update(1 / 60, pose, { beat: position, playing: position >= 0 });
    },
  };
}
