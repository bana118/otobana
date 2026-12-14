import * as THREE from 'three';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';
import { VRMLoaderPlugin, VRMUtils } from '@pixiv/three-vrm';
import { createDance } from './dance.js';
import { placeOnGround } from './ground.js';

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
let danceStyle = params.get('dance') ?? 'groove';
const audio = { bass: 0, energy: 0, playing: false };
window.otobana = {
  setAudio(bass, energy, playing) {
    audio.bass = bass;
    audio.energy = energy;
    audio.playing = playing;
  },
  setDance(name) {
    danceStyle = name;
    dance?.setStyle(name);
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

// 手を上げても切れないよう、頭上に余白を取って全身を収める
function frameCamera() {
  const fov = THREE.MathUtils.degToRad(camera.fov);
  const target = modelHeight * 0.58;
  const distance = (modelHeight * 0.66) / Math.tan(fov / 2);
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

    modelHeight = placeOnGround(vrm);
    dance = createDance(vrm, camera, danceStyle);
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

// 検証用: 時間を指定して姿勢を固定する。faceを渡すと表情と顔の寄りも指定できる
window.__pose = (t, a, face, zoom) => {
  if (!vrm || !dance) return;
  frozen = true;
  dance.seek(t, a);
  if (face) {
    for (const name of Object.keys(vrm.expressionManager.expressionMap)) vrm.expressionManager.setValue(name, face[name] ?? 0);
  }
  vrm.update(0);
  frameCamera();
  if (zoom) {
    camera.position.z *= 0.55;
    camera.position.y = modelHeight * 0.78;
    camera.lookAt(0, modelHeight * 0.78, 0);
  }
  if (face) {
    const head = vrm.humanoid.getRawBoneNode('head').getWorldPosition(new THREE.Vector3());
    camera.position.set(head.x, head.y + 0.06, 0.75);
    camera.lookAt(head.x, head.y + 0.06, 0);
  }
  renderer.render(scene, camera);
};
