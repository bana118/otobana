import * as THREE from 'three';
import { OutlineEffect } from 'three/examples/jsm/effects/OutlineEffect.js';
// MMDLoaderはthree.jsのr172で削除されたため、threeのバージョンを上げるときは代わりが必要
import { MMDLoader } from 'three/examples/jsm/loaders/MMDLoader.js';

const modelPath = new URLSearchParams(location.search).get('model');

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
scene.add(light);

let bounds = null;

// 今は静止しているため、変化があったときだけ描画して電池の消費を抑える
let scheduled = false;
function requestRender() {
  if (scheduled) return;
  scheduled = true;
  requestAnimationFrame(() => {
    scheduled = false;
    effect.render(scene, camera);
  });
}

// モデル全体が縦横どちらにも収まる距離までカメラを引く
function frameCamera() {
  if (!bounds) return;
  const size = bounds.getSize(new THREE.Vector3());
  const center = bounds.getCenter(new THREE.Vector3());
  const halfTan = Math.tan(THREE.MathUtils.degToRad(camera.fov) / 2);
  const distance = Math.max(size.y / 2, size.x / 2 / camera.aspect) * 1.08 / halfTan + size.z / 2;
  camera.position.set(center.x, center.y, center.z + distance);
  camera.lookAt(center);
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

// モデルの読み込み完了後もテクスチャは遅れて届くため、揃った時点で描き直す
const manager = new THREE.LoadingManager();
manager.onProgress = requestRender;
manager.onLoad = () => {
  requestRender();
  window.__ready = true;
};
manager.onError = (url) => console.warn(`読み込めないファイル: ${decodeURI(url)}`);

if (modelPath) {
  const url = `/model/${modelPath.split('/').map(encodeURIComponent).join('/')}`;
  new MMDLoader(manager).load(
    url,
    (mesh) => {
      mesh.frustumCulled = false;
      scene.add(mesh);
      bounds = new THREE.Box3().setFromObject(mesh);
      frameCamera();
      requestRender();
    },
    undefined,
    (error) => {
      console.error(`モデルを読み込めません: ${error}`);
      window.__error = String(error);
    },
  );
}
