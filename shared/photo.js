// What is done to a file before it is sent (a big photo made smaller, the sum of its content): the one copy of this code, carried byte for byte by the browser extension
// (extension/photo.js), the web page and the Obsidian plugin. The rules are the Android app's (mobile/shared Jpeg.kt).
// photo:begin v1
/**
 * JPEG only, above 2 MB, quality 85, no pixel removed, the photo's own details (EXIF: when, where, with what) copied across, and the
 * smaller copy used only when it is at least a tenth smaller. A photo that is more than its one picture (a motion photo's video, a second
 * picture, an HDR gain map), a screenshot, and anything that goes wrong or takes too long is sent as it is: an optimisation, not a promise.
 */
const PHOTO = (() => {
  const MIN_BYTES = 2 * 1024 * 1024, QUALITY = 0.85, MAX_PERCENT = 90, PIXEL_CAP = 16_000_000, TIME_MS = 10_000, HEAD_BYTES = 1 << 20;
  const SCREENSHOT = ['screenshot', 'screen shot', 'screen_shot', 'screen-shot', '截屏', '截图', '屏幕截图', '屏幕快照'];

  const isJpeg = (mime, name) => {
    const type = String(mime ?? '').toLowerCase().split(';')[0].trim();
    if (type === 'image/jpeg' || type === 'image/jpg') return true;
    if (type && type !== 'application/octet-stream') return false;
    return /\.jpe?g$/i.test(String(name ?? ''));
  };
  /** Is this a file the setting is about at all? Known from its name, type and size, without reading it */
  const applies = (mime, name, size) => isJpeg(mime, name) && size > MIN_BYTES && !SCREENSHOT.some((w) => String(name ?? '').toLowerCase().includes(w));
  const worthIt = (before, after) => after > 0 && after * 100 <= before * MAX_PERCENT;

  const latin = (b, from, to) => { let s = ''; for (let i = from; i < to; i += 8192) s += String.fromCharCode(...b.subarray(i, Math.min(to, i + 8192))); return s; };
  const XMP_EXTRAS = ['GCamera:MicroVideo', 'GCamera:MotionPhoto', 'Container:Directory', 'HDRGainMap', 'hdrgm:'];

  /**
   * What the start of a JPEG says: { exif (its whole block or null), width, height, turned (which way up, 1 = as stored), profile
   * (the name in its colour profile, '' when it has none), scanAt (where the picture data starts), blocks (making it again would lose
   * something, or that can't be told) }; null when it is not a JPEG.
   */
  function head(b) {
    if (b.length < 4 || b[0] !== 0xff || b[1] !== 0xd8) return null;
    let exif = null, cut = false, more = false, scanAt = -1, width = 0, height = 0, profile = '';
    let p = 2;
    while (p + 2 <= b.length && b[p] === 0xff) {
      const marker = b[p + 1];
      if (marker === 0xff) { p++; continue; }
      if (marker === 0xda) { scanAt = p; break; }
      if (marker === 0xd9) break;
      if (marker === 0x01 || (marker >= 0xd0 && marker <= 0xd7)) { p += 2; continue; }
      if (p + 4 > b.length) break;
      const length = (b[p + 2] << 8) | b[p + 3];
      if (length < 2) break;
      const end = p + 2 + length, body = p + 4, seen = Math.min(end, b.length);
      const id = latin(b, body, Math.min(seen, body + 40));
      if (marker === 0xe1 && id.startsWith('Exif\0\0')) { if (end > b.length) cut = true; else exif ??= b.slice(p, end); }
      else if (marker === 0xe1 && id.startsWith('http://ns.adobe.com/xap/1.0/\0')) { const xmp = latin(b, body, seen); more ||= XMP_EXTRAS.some((x) => xmp.includes(x)); }
      else if (marker === 0xe1 && id.startsWith('http://ns.adobe.com/xmp/extension/\0')) more = true;
      else if (marker === 0xe2 && id.startsWith('MPF\0')) more = true;
      else if (marker === 0xe2 && id.startsWith('ICC_PROFILE\0')) {
        const text = latin(b, body, seen).replace(/\0/g, '');       // the name is in plain or in two-byte letters, by version
        profile ||= /Display P3/i.test(text) ? 'p3' : /sRGB/i.test(text) ? 'srgb' : 'other';
      } else if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker) && end <= b.length) {
        height = (b[body + 1] << 8) | b[body + 2];
        width = (b[body + 3] << 8) | b[body + 4];
        if (b[body + 5] === 4) more = true;                          // four inks (print): a canvas has three
      }
      if (end > b.length) break;
      p = end;
    }
    return { exif, width, height, turned: turnOf(exif), profile, scanAt, blocks: more || cut || scanAt < 0 };
  }

  /** The way-up mark in an EXIF block (1–8), 1 when it has none. With `set`, writes that one in its place */
  function turnOf(exif, set) {
    if (!exif || exif.length < 20) return 1;
    const v = new DataView(exif.buffer, exif.byteOffset, exif.byteLength), t = 10;      // the TIFF part, after the marker, the length and "Exif\0\0"
    const little = v.getUint16(t) === 0x4949;
    try {
      const dir = t + v.getUint32(t + 4, little);
      for (let i = 0, n = v.getUint16(dir, little); i < n; i++) {
        const e = dir + 2 + i * 12;
        if (v.getUint16(e, little) === 0x0112) {
          const o = v.getUint16(e + 8, little);
          if (set) v.setUint16(e + 8, set, little);
          return o >= 1 && o <= 8 ? o : 1;
        }
      }
    } catch { /* cut short: as if it had none */ }
    return 1;
  }

  /** Does the picture end inside the file with nothing but padding after it? In picture data 0xFF is never followed by 0xD9 before the end */
  function endsClean(b, scanAt) {
    let i = scanAt;
    for (;;) {
      i = b.indexOf(0xff, i);
      if (i < 0 || i + 1 >= b.length) return false;
      if (b[i + 1] === 0xd9) break;
      i++;
    }
    for (i += 2; i < b.length; i++) if (b[i] !== 0) return false;
    return true;
  }

  /** `jpeg` with the EXIF block `exif` right after its first two bytes, in place of any it has */
  function withExif(jpeg, exif) {
    if (!exif) return jpeg;
    let p = 2, from = 2, to = 2;
    while (p + 4 <= jpeg.length && jpeg[p] === 0xff && jpeg[p + 1] !== 0xda && jpeg[p + 1] !== 0xd9) {
      const end = p + 2 + ((jpeg[p + 2] << 8) | jpeg[p + 3]);
      if (jpeg[p + 1] === 0xe1 && latin(jpeg, p + 4, p + 10) === 'Exif\0\0') { from = p; to = end; break; }
      p = end;
    }
    const out = new Uint8Array(jpeg.length - (to - from) + exif.length);
    out.set(jpeg.subarray(0, 2), 0);
    out.set(exif, 2);
    out.set(jpeg.subarray(2, from), 2 + exif.length);
    out.set(jpeg.subarray(to), 2 + exif.length + from - 2);
    return out;
  }

  const board = (w, h, space) => {
    const c = typeof OffscreenCanvas === 'function' ? new OffscreenCanvas(w, h) : Object.assign(document.createElement('canvas'), { width: w, height: h });
    const ctx = c.getContext('2d', { colorSpace: space });
    return ctx && (space === 'srgb' || ctx.getContextAttributes?.().colorSpace === space) ? { c, ctx } : null;
  };
  const encode = (c) => (c.convertToBlob ? c.convertToBlob({ type: 'image/jpeg', quality: QUALITY }) : new Promise((done) => { c.toBlob(done, 'image/jpeg', QUALITY); }));

  /**
   * A decoded photo comes turned the right way up already (there is no way to ask for it otherwise), so the smaller copy is upright and its
   * mark says so. That this browser does turn it is asked once, with a tiny picture: one that does not would leave photos lying on their side
   */
  let turns = null;
  const turnsByMark = () => (turns ??= (async () => {
    const { c, ctx } = board(2, 1, 'srgb');
    ctx.fillRect(0, 0, 2, 1);
    const quarterTurn = Uint8Array.from([0xff, 0xe1, 0, 34, 69, 120, 105, 102, 0, 0, 77, 77, 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0]);
    const tiny = await createImageBitmap(new Blob([withExif(new Uint8Array(await (await encode(c)).arrayBuffer()), quarterTurn)], { type: 'image/jpeg' }));
    return tiny.width === 1;
  })().catch(() => false));

  async function make(blob, late) {
    const start = head(new Uint8Array(await blob.slice(0, HEAD_BYTES).arrayBuffer()));
    if (!start || start.blocks || !(start.width > 0 && start.height > 0) || start.width * start.height > PIXEL_CAP || start.profile === 'other') return null;
    if (!endsClean(new Uint8Array(await blob.arrayBuffer()), start.scanAt)) return null;
    if (start.turned !== 1 && !(await turnsByMark())) return null;
    const [w, h] = start.turned >= 5 ? [start.height, start.width] : [start.width, start.height];
    const on = board(w, h, start.profile === 'p3' ? 'display-p3' : 'srgb');       // the photo's own colours
    if (!on || late()) return null;
    const picture = await createImageBitmap(blob);
    try {
      if (picture.width !== w || picture.height !== h || late()) return null;
      on.ctx.drawImage(picture, 0, 0);
    } finally { picture.close?.(); }
    const out = await encode(on.c);
    if (out?.type !== 'image/jpeg' || late()) return null;
    turnOf(start.exif, 1);
    const bytes = withExif(new Uint8Array(await out.arrayBuffer()), start.exif);
    return worthIt(blob.size, bytes.length) ? new Blob([bytes], { type: 'image/jpeg' }) : null;
  }

  // One at a time (a decoded photo takes tens of megabytes), and once for each file, so that sending again sends the same bytes
  let line = Promise.resolve();
  const made = new WeakMap();
  /** `blob` made smaller, or `blob` itself. Never fails */
  function smaller(blob, name, mime = blob.type) {
    if (!applies(mime, name, blob.size)) return Promise.resolve(blob);
    if (!made.has(blob)) {
      const turn = line.then(async () => {
        let over = false, timer;
        const limit = new Promise((done) => { timer = setTimeout(() => { over = true; done(null); }, TIME_MS); });
        const work = make(blob, () => over).catch(() => null);
        try { return (await Promise.race([work, limit])) ?? blob; } finally { clearTimeout(timer); }
      });
      line = turn;
      made.set(blob, turn);
    }
    return made.get(blob);
  }
  return { applies, worthIt, head, endsClean, withExif, smaller };
})();
/**
 * What tells this file's content from another's: goes with it as `x-dropit-sum`, so that a file changed and sent again within the minute,
 * under the same name and at the same size, is not taken for the same one. SHA-256 of each 4 MiB, then of those together (a big file is
 * never in memory whole), 22 characters. Every client works it out the same way. null when it can't be: the send goes on without it.
 */
async function contentSum(blob) {
  try {
    const PIECE = 4 * 1024 * 1024, sha = async (bytes) => new Uint8Array(await crypto.subtle.digest('SHA-256', bytes));
    const sums = [];
    for (let at = 0; at < blob.size; at += PIECE) sums.push(...await sha(await blob.slice(at, at + PIECE).arrayBuffer()));
    return btoa(String.fromCharCode(...(await sha(new Uint8Array(sums))).slice(0, 16))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  } catch { return null; }
}
// photo:end
