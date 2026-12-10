//! JNI bridge exposing `mw-core` + `mw-pxo` + `AndroidAudioMixer` to Kotlin (`rs.musicworld.android.engine.NativeEngine`).

mod audio_mixer;

use audio_mixer::AndroidAudioMixer;
use jni::objects::{JByteArray, JClass, JObjectArray, JShortArray, JString};
use jni::sys::jintArray;
use jni::sys::{jboolean, jdouble, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use mw_core::{GameState, MusicWorldGame, Renderer, TouchAction, SCREEN_HEIGHT, SCREEN_WIDTH};
use mw_pxo::songs::load_song_table;
use mw_pxo::PxoFile;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::{Arc, Mutex};

const FB_BYTES: usize = SCREEN_WIDTH * SCREEN_HEIGHT * 2; // 240 * 400 * 2 = 192,000 bytes

struct EngineBox {
    game: Mutex<GameInner>,
    audio: Arc<AndroidAudioMixer>,
    pending_vibrate: AtomicBool,
}

struct GameInner {
    game: MusicWorldGame,
    renderer: Renderer,
    rgb565_buf: Vec<i8>,
    last_hits: u32,
}

fn get_opt_path(env: &mut JNIEnv, s: &JString) -> Option<PathBuf> {
    if s.is_null() {
        return None;
    }
    let txt: String = env.get_string(s).ok()?.into();
    if txt.is_empty() {
        None
    } else {
        Some(PathBuf::from(txt))
    }
}

fn handle_ref<'a>(handle: jlong) -> Option<&'a EngineBox> {
    if handle == 0 {
        None
    } else {
        // SAFETY: Handle originates from `Box::into_raw` in `nativeCreate` and lives until `nativeDestroy`.
        Some(unsafe { &*(handle as *const EngineBox) })
    }
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeValidatePxo(
    mut env: JNIEnv,
    _class: JClass,
    pxo_path: JString,
) -> jstring {
    let msg = match get_opt_path(&mut env, &pxo_path) {
        None => "ERR:Empty path".to_string(),
        Some(path) => match PxoFile::open(&path) {
            Err(e) => format!("ERR:{e}"),
            Ok(pxo) => match load_song_table(&pxo) {
                Ok(songs) => format!("OK:{}", songs.len()),
                Err(e) => format!("ERR:{e}"),
            },
        },
    };
    env.new_string(msg)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Happy Tuney poses for the launcher, in this order: crowd squint, crowd blush ×4, crowd cheer,
/// results-screen laugh and jump, then the gameplay Big Tuney's rest, squash and stretch frames.
/// All are decoded from the user's own `MusicWorld.pxo`.
fn mascot_sprite_addrs(pxo: &PxoFile) -> Vec<u32> {
    use mw_core::assets::addr;
    let crowd = |i: u32| pxo.read_ptr(addr::CROWD_TABLE + i * 4).ok();
    [8, 9, 11, 13, 16]
        .into_iter()
        .filter_map(crowd)
        .chain([addr::CROWD_TUNEY_CHEER[1]])
        .chain(addr::RESULT_HAPPY_TUNEY)
        .chain(
            [0, 1, 3]
                .into_iter()
                .filter_map(|i| pxo.read_ptr(addr::BIG_TUNEY_TABLE + i * 4).ok()),
        )
        .collect()
}

/// Returns `[count, (width, height, ARGB pixels…)…]`, or null if the game can't be read.
#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeMascotSprites(
    mut env: JNIEnv,
    _class: JClass,
    pxo_path: JString,
) -> jintArray {
    let Some(path) = get_opt_path(&mut env, &pxo_path) else {
        return std::ptr::null_mut();
    };
    let Ok(pxo) = PxoFile::open(&path) else {
        return std::ptr::null_mut();
    };
    let mut out: Vec<i32> = vec![0];
    for va in mascot_sprite_addrs(&pxo) {
        let Ok(spr) = mw_pxo::sprite::Sprite::decode(&pxo, va) else {
            continue;
        };
        let (w, h) = (spr.width as usize, spr.height as usize);
        if w == 0 || h == 0 || spr.pixels.len() < w * h {
            continue;
        }
        out.push(w as i32);
        out.push(h as i32);
        let palette = &spr.palettes_565[3];
        out.extend(spr.pixels[..w * h].iter().map(|&idx| {
            if Some(idx) == spr.transparent_index {
                return 0;
            }
            let c = palette.get(idx as usize).copied().unwrap_or(0) as u32;
            let (r, g, b) = ((c >> 11) & 31, (c >> 5) & 63, c & 31);
            let (r, g, b) = (
                (r << 3) | (r >> 2),
                (g << 2) | (g >> 4),
                (b << 3) | (b >> 2),
            );
            (0xFF00_0000 | (r << 16) | (g << 8) | b) as i32
        }));
        out[0] += 1;
    }
    match env.new_int_array(out.len() as i32) {
        Ok(arr) => {
            if env.set_int_array_region(&arr, 0, &out).is_err() {
                return std::ptr::null_mut();
            }
            arr.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[allow(clippy::too_many_arguments)]
#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeCreate(
    mut env: JNIEnv,
    _class: JClass,
    pxo_path: JString,
    sf2_path: JString,
    music_dir: JString,
    sounds_dir: JString,
    save_path: JString,
    unlock_all: jboolean,
    midi_only: jboolean,
) -> jlong {
    let Some(pxo_pb) = get_opt_path(&mut env, &pxo_path) else {
        return 0;
    };
    let sf2_pb = get_opt_path(&mut env, &sf2_path);
    let music_pb = get_opt_path(&mut env, &music_dir);
    let sounds_pb = get_opt_path(&mut env, &sounds_dir);
    let save_pb = get_opt_path(&mut env, &save_path);

    let Ok(pxo) = PxoFile::open(&pxo_pb) else {
        return 0;
    };

    let audio = Arc::new(AndroidAudioMixer::new(
        &pxo,
        sf2_pb.as_deref(),
        music_pb.as_deref(),
        sounds_pb.as_deref(),
        midi_only != JNI_FALSE,
    ));

    let Ok(mut game) = MusicWorldGame::with_save_path(pxo, save_pb) else {
        return 0;
    };
    game.set_unlock_all(unlock_all != JNI_FALSE);

    let boxed = Box::new(EngineBox {
        game: Mutex::new(GameInner {
            game,
            renderer: Renderer::new(),
            rgb565_buf: vec![0i8; FB_BYTES],
            last_hits: 0,
        }),
        audio,
        pending_vibrate: AtomicBool::new(false),
    });
    Box::into_raw(boxed) as jlong
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: Reclaims the pointer allocated by `nativeCreate`.
        unsafe {
            let _ = Box::from_raw(handle as *mut EngineBox);
        }
    }
}

/// Steps the game engine by `dt_ms`, drains audio commands, renders `240x400` RGB565 into `out_rgb565`,
/// and returns status bitflags:
/// - bit 0: `exit_requested`
/// - bit 1: `is_paused`
/// - bit 2: `is_gameplay`
/// - bit 3: `vibrate_pulse`
/// - bits 8..11: `volume (0..=7)`
#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeStepAndRenderRgb565(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    dt_ms: jdouble,
    out_rgb565: JByteArray,
) -> jint {
    let Some(engine) = handle_ref(handle) else {
        return 0;
    };
    let Ok(mut g) = engine.game.lock() else {
        return 0;
    };

    let audio_clock = if g.game.state == GameState::Gameplay {
        engine.audio.bgm_time_ms()
    } else {
        None
    };

    g.game.update(dt_ms.clamp(0.0, 100.0), audio_clock);
    for cmd in g.game.drain_audio_commands() {
        engine.audio.handle_command(cmd);
    }

    // Trigger short hardware haptic feedback on note hits when in-game Vibration is enabled
    if g.game.save.vibration {
        if let Some(sess) = g.game.session() {
            let hits = sess.total_notes_hit;
            if hits > g.last_hits {
                engine.pending_vibrate.store(true, Ordering::Relaxed);
            }
            g.last_hits = hits;
        } else {
            g.last_hits = 0;
        }
    }

    let GameInner {
        game,
        renderer,
        rgb565_buf,
        ..
    } = &mut *g;
    game.render(renderer);

    // Pack `u16` RGB565 little-endian bytes directly into Android's `Bitmap.Config.RGB_565` byte array
    for (idx, &px) in renderer.fb.iter().enumerate() {
        let [lo, hi] = px.to_le_bytes();
        rgb565_buf[idx * 2] = lo as i8;
        rgb565_buf[idx * 2 + 1] = hi as i8;
    }
    let _ = env.set_byte_array_region(&out_rgb565, 0, rgb565_buf);

    let mut flags: jint = 0;
    if game.exit_requested {
        flags |= 1;
    }
    let is_gameplay = game.state == GameState::Gameplay;
    let is_paused = is_gameplay && game.session().map(|s| s.paused).unwrap_or(false);
    if is_paused {
        flags |= 1 << 1;
    }
    if is_gameplay {
        flags |= 1 << 2;
    }
    if engine.pending_vibrate.swap(false, Ordering::Relaxed) {
        flags |= 1 << 3;
    }
    flags |= ((game.volume as jint) & 0x7) << 8;
    flags
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeRenderAudio(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    out_pcm: JShortArray,
) -> jint {
    let Some(engine) = handle_ref(handle) else {
        return 0;
    };
    let Ok(len) = env.get_array_length(&out_pcm) else {
        return 0;
    };
    let len = len.max(0) as usize;
    if len == 0 {
        return 0;
    }
    let mut buf = vec![0i16; len];
    let frames = engine.audio.render_i16(&mut buf);
    let _ = env.set_short_array_region(&out_pcm, 0, &buf);
    frames as jint
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeTouch(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    action: jint,
    x: jint,
    y: jint,
) {
    let Some(engine) = handle_ref(handle) else {
        return;
    };
    let act = match action {
        0 => TouchAction::Down,
        1 => TouchAction::Move,
        _ => TouchAction::Up,
    };
    if let Ok(mut g) = engine.game.lock() {
        g.game.on_touch(
            act,
            x.clamp(0, (SCREEN_WIDTH - 1) as jint),
            y.clamp(0, (SCREEN_HEIGHT - 1) as jint),
        );
        for cmd in g.game.drain_audio_commands() {
            engine.audio.handle_command(cmd);
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeTogglePause(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    let Some(engine) = handle_ref(handle) else {
        return;
    };
    if let Ok(mut g) = engine.game.lock() {
        g.game.toggle_pause();
        for cmd in g.game.drain_audio_commands() {
            engine.audio.handle_command(cmd);
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeSetVolume(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    vol: jint,
) {
    let Some(engine) = handle_ref(handle) else {
        return;
    };
    if let Ok(mut g) = engine.game.lock() {
        g.game.set_volume(vol.clamp(0, 7) as u8);
        for cmd in g.game.drain_audio_commands() {
            engine.audio.handle_command(cmd);
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeSetUnlockAll(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    unlock: jboolean,
) {
    let Some(engine) = handle_ref(handle) else {
        return;
    };
    if let Ok(mut g) = engine.game.lock() {
        g.game.set_unlock_all(unlock != JNI_FALSE);
    }
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeDjLaneKey(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    lane: jint,
) {
    let Some(engine) = handle_ref(handle) else {
        return;
    };
    if let Ok(mut g) = engine.game.lock() {
        g.game.on_dj_lane_key(lane.clamp(0, 4) as usize);
        for cmd in g.game.drain_audio_commands() {
            engine.audio.handle_command(cmd);
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeFlacTrackCount(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jint {
    handle_ref(handle)
        .map(|e| e.audio.flac_track_count as jint)
        .unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeHasSoundfont(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jboolean {
    if handle_ref(handle)
        .map(|e| e.audio.has_soundfont)
        .unwrap_or(false)
    {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

/// Progress of the running firmware import, in permille (0..=1000).
static IMPORT_PROGRESS: AtomicU32 = AtomicU32::new(0);

#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeImportProgress(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    IMPORT_PROGRESS.load(Ordering::Relaxed) as jint
}

/// Import Music World from the files of a phone firmware package (`MPEH.fls`, CUST `.dfat`).
/// Writes `<out_dir>/MusicWorld.pxo` and, with `render_music`, the 15 tracks rendered by the
/// phone's own synth into `<music_dir>` under the recorded-track names. Returns `OK\n<report>`
/// when the game is ready, otherwise `ERR\n<report>`.
#[no_mangle]
pub extern "system" fn Java_rs_musicworld_android_engine_NativeEngine_nativeImportFirmware(
    mut env: JNIEnv,
    _class: JClass,
    paths: JObjectArray,
    out_dir: JString,
    music_dir: JString,
    render_music: jboolean,
) -> jstring {
    IMPORT_PROGRESS.store(0, Ordering::Relaxed);
    let msg = (|| -> Result<String, String> {
        let out = get_opt_path(&mut env, &out_dir).ok_or("no output folder")?;
        let music = get_opt_path(&mut env, &music_dir);
        let n = env.get_array_length(&paths).map_err(|e| e.to_string())?;
        let mut files = Vec::new();
        for i in 0..n {
            let obj = env
                .get_object_array_element(&paths, i)
                .map_err(|e| e.to_string())?;
            let path: String = env
                .get_string(&JString::from(obj))
                .map_err(|e| e.to_string())?
                .into();
            let bytes = std::fs::read(&path).map_err(|e| format!("{path}: {e}"))?;
            files.push(bytes);
        }
        let refs: Vec<(&str, &[u8])> = files.iter().map(|b| ("", b.as_slice())).collect();
        let mut imp = mw_firmware::import(&refs);
        drop(refs);
        if !imp.game_ready() {
            return Err(imp.report());
        }
        IMPORT_PROGRESS.store(50, Ordering::Relaxed);
        std::fs::create_dir_all(&out).map_err(|e| e.to_string())?;
        std::fs::write(out.join("MusicWorld.pxo"), imp.pxo.as_ref().unwrap())
            .map_err(|e| e.to_string())?;
        if render_music != JNI_FALSE {
            if let (Some(music), Some(engine)) = (music, imp.load_engine()) {
                let tracks = imp.render_music(&engine, &mut |p| {
                    if let mw_firmware::MusicProgress::Track { index, count, secs } = p {
                        let frac = (index as f64 + (secs / 90.0).min(0.95)) / count as f64;
                        IMPORT_PROGRESS.store(50 + (frac * 950.0) as u32, Ordering::Relaxed);
                    }
                });
                if let Some(tracks) = tracks {
                    std::fs::create_dir_all(&music).map_err(|e| e.to_string())?;
                    for (t, pcm) in &tracks {
                        std::fs::write(
                            music.join(audio_mixer::recorded_wav_name(*t)),
                            mw_jbs::wav(pcm, 2),
                        )
                        .map_err(|e| e.to_string())?;
                    }
                }
            }
        }
        IMPORT_PROGRESS.store(1000, Ordering::Relaxed);
        Ok(imp.report())
    })();
    let text = match msg {
        Ok(r) => format!("OK\n{r}"),
        Err(r) => format!("ERR\n{r}"),
    };
    env.new_string(text)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}
