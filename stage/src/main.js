import * as THREE from 'three';
import { CCDIKSolver } from 'three/examples/jsm/animation/CCDIKSolver.js';
import { MMDAnimationHelper } from 'three/examples/jsm/animation/MMDAnimationHelper.js';
import { MMDPhysics } from 'three/examples/jsm/animation/MMDPhysics.js';
import { OutlineEffect } from 'three/examples/jsm/effects/OutlineEffect.js';
// MMDLoaderはthree.jsのr172で削除されたため、threeのバージョンを上げるときは代わりが必要
import { MMDLoader } from 'three/examples/jsm/loaders/MMDLoader.js';
import { Facing } from './facing.js';
import { Motion } from './motion.js';
import { coverUnderwear, SkirtLimiter } from './skirt.js';
import { SleeveSmoother } from './smoothing.js';
import { parseVmd } from './vmd.js';

const params = new URLSearchParams(location.search);

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
renderer.setClearColor(0x000000, 0);
document.body.appendChild(renderer.domElement);
const effect = new OutlineEffect(renderer);

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(25, 1, 1, 500);
scene.add(new THREE.AmbientLight(0xffffff, 1.5));
const light = new THREE.DirectionalLight(0xffffff, 1.1);
light.position.set(-0.5, 1, 1);
// 物理演算はモデルが原点にある前提なので、向きの調整はモデルではなくカメラと光を回して行う
const view = new THREE.Group();
view.add(camera, light, light.target);
scene.add(view);

let size = null;

// 再生位置はアプリから届いた時点の値と時刻を覚えておき、現在の位置はそこから計算する
let playback = { position: 0, playing: false, speed: 1, receivedAt: 0 };
window.setPlayback = (position, playing, speed) => {
  playback = { position, playing, speed, receivedAt: performance.now() };
  requestRender();
};
function songTime(now) {
  return playback.position + (playback.playing ? ((now - playback.receivedAt) / 1000) * playback.speed : 0);
}

let character = null;

const MIN_FRAME_MS = 15;
// 止まった後も、揺れている髪や服が落ち着くまでは描画を続ける
const SETTLE_MS = 2000;
const SEEK_THRESHOLD = 0.5;

// 読み込み途中の姿勢や、テクスチャの無い状態を見せないための印
let revealed = false;
let scheduled = false;
let lastFrame = 0;
let activeUntil = 0;

function requestRender() {
  if (!revealed || scheduled) return;
  scheduled = true;
  requestAnimationFrame(tick);
}

function tick(now) {
  scheduled = false;
  if (character) {
    // 120Hzの画面でも60fpsに抑えて電池の消費を減らす
    if (now - lastFrame < MIN_FRAME_MS) {
      requestRender();
      return;
    }
    if (playback.playing) activeUntil = now + SETTLE_MS;
    character.update(now, Math.min((now - lastFrame) / 1000, 0.1));
    if (now < activeUntil) requestRender();
  }
  lastFrame = now;
  effect.render(scene, camera);
}

class Character {
  constructor(mesh, motion) {
    this.motion = motion;
    this.facing = Facing.measure(motion);
    this.mesh = mesh;
    const mmd = mesh.geometry.userData.MMD;
    const bones = mesh.skeleton.bones;
    this.ik = new CCDIKSolver(mesh, mmd.iks.filter((ik) => !motion.disabledIks.has(bones[ik.target].name)));
    this.grant = new MMDAnimationHelper().createGrantSolver(mesh);
    if (window.Ammo && mmd.rigidBodies.length > 0) {
      // 剛体をつなぐ位置は今の姿勢を基準に決まるため、必ず元の姿勢で作る
      motion.resetPose();
      mesh.updateMatrixWorld(true);
      // 画面の更新間隔と刻みが近いと、1回の更新で進む量がばらついて震えて見えるため、十分に細かくする
      this.physics = new MMDPhysics(mesh, mmd.rigidBodies, mmd.constraints, { unitStep: 1 / 240, maxStepNum: 24 });
      this.sleeves = new SleeveSmoother(mesh, mmd.rigidBodies);
      this.skirt = new SkirtLimiter(mesh, mmd.rigidBodies);
    }
    this.time = this.targetTime(performance.now());
    this.pose();
    this.settlePhysics();
  }

  targetTime(now) {
    return Math.max(songTime(now), 0) % this.motion.duration;
  }

  pose() {
    this.motion.apply(this.time);
    this.mesh.updateMatrixWorld(true);
    this.ik.update();
    this.grant.update();
    this.mesh.updateMatrixWorld(true);
  }

  update(now, delta) {
    const target = this.targetTime(now);
    const jumped = Math.abs(target - this.time) > SEEK_THRESHOLD;
    if (jumped || !playback.playing) {
      this.time = target;
    } else {
      // 再生位置の通知のわずかなずれで動きが飛ばないよう、少しずつ合わせる
      const expected = this.time + delta * playback.speed;
      this.time = expected + (target - expected) * 0.1;
    }
    this.pose();
    this.facing?.applyTo(view, this.time);
    if (jumped) this.settlePhysics();
    else this.physics?.update(delta);
    this.sleeves?.update(delta);
    this.skirt?.update();
  }

  // 姿勢が大きく飛んだときに、髪や服が振り回されないよう落ち着いた状態から始める
  settlePhysics() {
    this.physics?.reset();
    this.physics?.warmup(60);
    this.sleeves?.reset();
  }
}

// モデル全体が縦横どちらにも収まる距離までカメラを引く
function frameCamera() {
  if (!size) return;
  const halfTan = Math.tan(THREE.MathUtils.degToRad(camera.fov) / 2);
  const distance = Math.max(size.y / 2, size.x / 2 / camera.aspect) * 1.08 / halfTan + size.z / 2;
  camera.position.set(0, 0, distance);
}

function resize() {
  const width = window.innerWidth;
  const height = window.innerHeight;
  if (!width || !height) return;
  renderer.setSize(width, height, false);
  camera.aspect = width / height;
  camera.updateProjectionMatrix();
  frameCamera();
  requestRender();
}
window.addEventListener('resize', resize);
resize();

const fileUrl = (root, path) => `/${root}/${path.split('/').map(encodeURIComponent).join('/')}`;

const manager = new THREE.LoadingManager();
// モデル本体の読み込み後も、テクスチャは遅れて届く
const texturesLoaded = new Promise((resolve) => { manager.onLoad = resolve; });
manager.onError = (url) => console.warn(`読み込めないファイル: ${decodeURI(url)}`);

async function loadVmd(path) {
  if (!path) return null;
  const response = await fetch(fileUrl('motion', path));
  if (!response.ok) throw new Error(`${path}: ${response.status}`);
  return parseVmd(await response.arrayBuffer());
}

// 髪や服の揺れに使う。読み込めなくても踊りや歌は再生できるので続行する
async function loadPhysicsEngine() {
  try {
    await new Promise((resolve, reject) => {
      const script = document.createElement('script');
      script.src = 'ammo.wasm.js';
      script.onload = resolve;
      script.onerror = reject;
      document.head.appendChild(script);
    });
    window.Ammo = await window.Ammo();
  } catch (error) {
    window.Ammo = undefined;
    console.warn(`物理演算を使えません: ${error}`);
  }
}

async function loadMotion() {
  if (!params.get('motion')) return null;
  const [body, face] = await Promise.all([loadVmd(params.get('motion')), loadVmd(params.get('face')), loadPhysicsEngine()]);
  return { body, face };
}

async function start() {
  const [mesh, motionData] = await Promise.all([
    new MMDLoader(manager).loadAsync(fileUrl('model', params.get('model'))),
    // モーションを読み込めなくても、モデルだけは表示する
    loadMotion().catch((error) => {
      console.error(`モーションを読み込めません: ${error}`);
      return null;
    }),
  ]);
  await texturesLoaded;

  mesh.frustumCulled = false;
  coverUnderwear(mesh);
  scene.add(mesh);
  const bounds = new THREE.Box3().setFromObject(mesh);
  size = bounds.getSize(new THREE.Vector3());
  bounds.getCenter(view.position);
  if (motionData) {
    const motion = new Motion(mesh, motionData.body, motionData.face);
    // 長い髪などは、揺れると元の姿勢より下まで届くことがある
    const margin = size.y * 0.12;
    size.y += margin;
    view.position.y -= margin / 2;
    character = new Character(mesh, motion);
  }
  frameCamera();
  reveal();
}

function reveal() {
  // 最初の描画はテクスチャの転送などで時間がかかるため、見えないうちに済ませてから浮かび上がらせる
  effect.render(scene, camera);
  requestAnimationFrame((now) => {
    revealed = true;
    lastFrame = now;
    activeUntil = now + SETTLE_MS;
    requestRender();
    renderer.domElement.classList.add('revealed');
  });
}

if (params.get('model')) {
  start().then(
    () => { window.__ready = true; },
    (error) => {
      console.error(`読み込めません: ${error}`);
      window.__error = String(error);
    },
  );
}
