import * as THREE from 'three';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';
import { VRMLoaderPlugin, VRMUtils } from '@pixiv/three-vrm';
import { createDance } from './dance.js';
import { chibify } from './chibify.js';

const params = new URLSearchParams(location.search);
const modelUrl = params.get('model') ?? '/model/model.vrm';

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
renderer.setClearColor(0x000000, 0);
renderer.outputColorSpace = THREE.SRGBColorSpace;
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(30, 1, 0.1, 20);
scene.add(new THREE.AmbientLight(0xffffff, 1.2));
const light = new THREE.DirectionalLight(0xffffff, 1.6);
light.position.set(1, 1.5, 2);
scene.add(light);

// Kotlin側から毎フレーム渡される音の情報
const audio = { bass: 0, energy: 0, playing: false };
window.otobana = {
  setAudio(bass, energy, playing) {
    audio.bass = bass;
    audio.energy = energy;
    audio.playing = playing;
  },
};

let vrm = null;
let dance = null;
let modelHeight = 1;

function resize() {
  const w = window.innerWidth;
  const h = window.innerHeight;
  renderer.setSize(w, h, false);
  camera.aspect = w / h;
  camera.updateProjectionMatrix();
  frameCamera();
}

// キャラクター全体が画面の高さに収まるようにカメラを引く
function frameCamera() {
  const fov = THREE.MathUtils.degToRad(camera.fov);
  const target = modelHeight * 0.5;
  const distance = (modelHeight * 0.62) / Math.tan(fov / 2);
  camera.position.set(0, target, distance);
  camera.lookAt(0, target, 0);
}

const loader = new GLTFLoader();
loader.register((parser) => new VRMLoaderPlugin(parser));
loader.load(
  modelUrl,
  (gltf) => {
    vrm = gltf.userData.vrm;
    VRMUtils.removeUnnecessaryVertices(gltf.scene);
    VRMUtils.rotateVRM0(vrm);
    vrm.scene.traverse((o) => { o.frustumCulled = false; });
    scene.add(vrm.scene);

    modelHeight = chibify(vrm, {
      head: Number(params.get('head') ?? 1.75),
      body: Number(params.get('body') ?? 0.8),
      legs: Number(params.get('legs') ?? 0.72),
      tails: Number(params.get('tails') ?? 0.5),
    });
    dance = createDance(vrm);
    resize();
    window.__ready = true;
  },
  undefined,
  (error) => {
    console.error(error);
    window.__error = String(error);
  },
);

window.addEventListener('resize', resize);
resize();

const clock = new THREE.Clock();
let frozen = false;
renderer.setAnimationLoop(() => {
  if (frozen) return;
  const dt = Math.min(clock.getDelta(), 0.1);
  if (vrm && dance) {
    dance.update(dt, audio);
    vrm.update(dt);
  }
  renderer.render(scene, camera);
});

// 検証用: 時間を指定して姿勢を固定する
window.__pose = (t, a) => {
  if (!vrm || !dance) return;
  frozen = true;
  dance.seek(t, a);
  vrm.update(0);
  renderer.render(scene, camera);
};
