import * as THREE from 'three';
import { smooth } from './moves.js';

const BLINK_CLOSE = 0.07;
const BLINK_OPEN = 0.14;

/**
 * 表情と視線。笑顔などの表情は途中の値だと目の形が崩れるモデルが多いため、
 * 中途半端な値で止めず、閉じ切るか開き切るかのどちらかに素早く移す
 */
export function createFace(vrm, camera) {
  const gaze = new THREE.Object3D();
  if (vrm.lookAt) vrm.lookAt.target = gaze;
  const glance = new THREE.Vector2();
  let glanceTimer = 2;
  let blinkTimer = 1.5;
  let blinkTime = Infinity;
  let smileOn = false;
  let smile = 0;
  let joyOn = false;
  let joy = 0;
  let mouth = 0;

  return {
    update(dt, pose, { beat, playing }) {
      const em = vrm.expressionManager;
      smileOn = pose.smile[0] > (smileOn ? 0.3 : 0.6);
      joyOn = pose.joy[0] > (joyOn ? 0.3 : 0.6);
      joy = Math.min(1, Math.max(0, joy + (joyOn ? dt : -dt) / 0.12));
      const wasClosed = Math.max(smile, joy) > 0.5;
      smile = Math.min(1, Math.max(0, smile + (smileOn ? dt : -dt) / 0.12));

      blinkTimer -= dt;
      blinkTime += dt;
      if (blinkTimer <= 0) {
        blinkTime = 0;
        // ときどき続けて2回まばたきする
        blinkTimer = Math.random() < 0.18 ? 0.32 : 2 + Math.random() * 3.5;
      }
      const blink = blinkTime < BLINK_CLOSE
        ? smooth(blinkTime / BLINK_CLOSE)
        : 1 - smooth((blinkTime - BLINK_CLOSE) / BLINK_OPEN);
      if (wasClosed) blinkTimer = Math.max(blinkTimer, 0.8);

      const target = playing ? pose.mouth[0] * (0.75 + 0.25 * Math.sin(Math.PI * beat)) : 0;
      mouth += (target - mouth) * Math.min(1, dt * 6);

      if (em) {
        const laugh = smooth(joy);
        em.setValue('happy', laugh);
        em.setValue('relaxed', smooth(smile) * (1 - laugh));
        // 笑い目とまばたきが重なると、まぶたが二重に動いて崩れる
        em.setValue('blink', blink * (1 - smooth(Math.max(smile, joy))));
        em.setValue('aa', mouth * (1 - laugh));
      }

      glanceTimer -= dt;
      if (glanceTimer <= 0) {
        const away = Math.random() < 0.35;
        glance.set(away ? (Math.random() - 0.5) * 1.6 : 0, away ? (Math.random() - 0.5) * 0.5 : 0);
        glanceTimer = away ? 0.5 + Math.random() * 0.6 : 1.8 + Math.random() * 2.5;
      }
      gaze.position.copy(camera.position);
      gaze.position.x += glance.x;
      gaze.position.y += 0.3 + glance.y;
      gaze.updateMatrixWorld();
    },
  };
}
