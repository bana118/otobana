const FPS = 30;
const HEADER_BYTES = 50;
const BONE_FRAME_BYTES = 111;
const MORPH_FRAME_BYTES = 23;
const CAMERA_FRAME_BYTES = 61;
const LIGHT_FRAME_BYTES = 28;
const SHADOW_FRAME_BYTES = 9;

const decoder = new TextDecoder('shift_jis');

function readName(bytes, offset, length) {
  let end = offset;
  while (end < offset + length && bytes[end] !== 0) end++;
  return decoder.decode(bytes.subarray(offset, end));
}

// 名前ごとのキーフレームの位置を、時刻順に並べて返す
function groupFrames(bytes, view, start, count, stride) {
  const groups = new Map();
  // 同じ名前が何万回も続くため、生のバイト列をキーにして文字コードの変換を省く
  const names = new Map();
  for (let i = 0; i < count; i++) {
    const offset = start + i * stride;
    let key = '';
    for (let j = 0; j < 15 && bytes[offset + j] !== 0; j++) key += String.fromCharCode(bytes[offset + j]);
    let offsets = names.get(key);
    if (!offsets) {
      offsets = [];
      names.set(key, offsets);
      groups.set(readName(bytes, offset, 15), offsets);
    }
    offsets.push(offset);
  }
  for (const offsets of groups.values()) {
    offsets.sort((a, b) => view.getUint32(a + 15, true) - view.getUint32(b + 15, true));
  }
  return groups;
}

/**
 * VMDを読み込む。モーションキャプチャのデータは数十万キーになり、three.jsのMMDLoaderでは
 * 1キーごとにオブジェクトを作ってメモリを大量に使うため、型付き配列に直接読み込む
 */
export function parseVmd(buffer) {
  const bytes = new Uint8Array(buffer);
  const view = new DataView(buffer);
  if (!readName(bytes, 0, 30).startsWith('Vocaloid Motion Data')) throw new Error('VMDファイルではありません');

  let offset = HEADER_BYTES;
  const section = (stride) => {
    const count = offset + 4 <= bytes.length ? view.getUint32(offset, true) : 0;
    const start = offset + 4;
    offset = start + count * stride;
    return { start, count };
  };

  const bones = new Map();
  const boneSection = section(BONE_FRAME_BYTES);
  for (const [name, offsets] of groupFrames(bytes, view, boneSection.start, boneSection.count, BONE_FRAME_BYTES)) {
    const n = offsets.length;
    const track = { times: new Float32Array(n), positions: new Float32Array(n * 3), rotations: new Float32Array(n * 4), curves: new Uint8Array(n * 16) };
    offsets.forEach((o, i) => {
      track.times[i] = view.getUint32(o + 15, true) / FPS;
      const f = (j) => view.getFloat32(o + 19 + j * 4, true);
      // MMDは左手系、three.jsは右手系
      track.positions.set([f(0), f(1), -f(2)], i * 3);
      track.rotations.set([-f(3), -f(4), f(5), f(6)], i * 4);
      track.curves.set(bytes.subarray(o + 47, o + 63), i * 16);
    });
    bones.set(name, track);
  }

  const morphs = new Map();
  const morphSection = section(MORPH_FRAME_BYTES);
  for (const [name, offsets] of groupFrames(bytes, view, morphSection.start, morphSection.count, MORPH_FRAME_BYTES)) {
    morphs.set(name, {
      times: Float32Array.from(offsets, (o) => view.getUint32(o + 15, true) / FPS),
      weights: Float32Array.from(offsets, (o) => view.getFloat32(o + 19, true)),
    });
  }

  section(CAMERA_FRAME_BYTES);
  section(LIGHT_FRAME_BYTES);
  section(SHADOW_FRAME_BYTES);

  // 足をIKではなく回転で動かすモーションは、ここでIKを無効にしている
  const disabledIks = new Set();
  if (offset + 4 <= bytes.length && view.getUint32(offset, true) > 0) {
    const count = view.getUint32(offset + 9, true);
    for (let i = 0; i < count; i++) {
      const o = offset + 13 + i * 21;
      if (o + 21 > bytes.length) break;
      if (bytes[o + 20] === 0) disabledIks.add(readName(bytes, o, 20));
    }
  }

  let duration = 0;
  for (const { times } of [...bones.values(), ...morphs.values()]) duration = Math.max(duration, times[times.length - 1]);
  return { bones, morphs, disabledIks, duration, boneFrames: boneSection.count, lastFrame: Math.round(duration * FPS) };
}
