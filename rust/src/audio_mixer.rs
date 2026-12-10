//! Pure-Rust stereo audio mixer for Android `AudioTrack` (`44100 Hz`, interleaved stereo `i16`).
//!
//! Plays optional hardware-recorded `.flac` / `.wav` tracks via `claxon` / `hound` with automatic
//! fallback to `rustysynth` SoundFont MIDI synthesis, mixed with all 7 PXO WAV sound effects.

use mw_core::AudioCommand;
use mw_pxo::audio::{extract_midi, extract_wav, MidiTrack, WavSfx};
use mw_pxo::PxoFile;
use rustysynth::{MidiFile, MidiFileSequencer, SoundFont, Synthesizer, SynthesizerSettings};
use std::collections::HashMap;
use std::fs::File;
use std::io::Cursor;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};

pub const OUTPUT_SAMPLE_RATE: u32 = 44_100;

struct PlayingSfx {
    samples: Arc<Vec<f32>>, // interleaved stereo at OUTPUT_SAMPLE_RATE
    pos: usize,
}

struct ActivePcmBgm {
    samples: Arc<Vec<f32>>, // interleaved stereo at OUTPUT_SAMPLE_RATE
    pos: usize,
    looping: bool,
}

struct MixerInner {
    sequencer: Option<MidiFileSequencer>,
    midi_files: HashMap<MidiTrack, Arc<MidiFile>>,
    active_pcm_bgm: Option<ActivePcmBgm>,
    wav_sfx: HashMap<WavSfx, Arc<Vec<f32>>>,
    active_sfx: Vec<PlayingSfx>,
    volume: f32,
    paused: bool,
    bgm_playing: bool,
    tmp_left: Vec<f32>,
    tmp_right: Vec<f32>,
}

pub struct AndroidAudioMixer {
    inner: Mutex<MixerInner>,
    bgm_frames_played: AtomicU64,
    bgm_active: AtomicBool,
    recorded_paths: HashMap<MidiTrack, PathBuf>,
    recorded_cache: Mutex<HashMap<MidiTrack, Arc<Vec<f32>>>>,
    pub has_soundfont: bool,
    pub flac_track_count: usize,
}

fn candidate_recorded_names(track: MidiTrack) -> &'static [&'static str] {
    match track {
        MidiTrack::TitleScreen => &["01 - Title Screen.flac"],
        MidiTrack::Level01MorningDew => &["02 - Morning Dew.flac"],
        MidiTrack::Level02Picnic => &["03 - Picnic.flac"],
        MidiTrack::Level03KissOfFlowercula => &["04 - Kiss of Flowercula.flac"],
        MidiTrack::Level04JungleDrum => &["05 - Jungle Drum.flac"],
        MidiTrack::Level05WorshipTheWild => &["06 - Worship the Wild.flac"],
        MidiTrack::Level06KonggasDance => &["07 - Kongga_s Dance.flac", "07 - Kongga's Dance.flac"],
        MidiTrack::Level07FutureCity => &["08 - Future City.flac"],
        MidiTrack::Level08ElectricalParade => &["09 - Electrical Parade.flac"],
        MidiTrack::Level09SpaceInvader => &["10 - Space Invader.flac"],
        MidiTrack::Level10PrinceShutter => &["11 - Prince Shutter.flac"],
        MidiTrack::IntroFanfare => &["12 - Fanfare.flac"],
        MidiTrack::GameOver => &["Game Over.wav", "Game Over.flac"],
        MidiTrack::ScoreCounting => &["Score Counting.wav", "Score Counting.flac"],
        MidiTrack::IntroAttack => &["Intro Attack.wav", "Intro Attack.flac"],
    }
}

/// File name used for a phone-exact render of `track` (the recorded-track name, as `.wav`).
pub fn recorded_wav_name(track: MidiTrack) -> String {
    let n = candidate_recorded_names(track)[0];
    format!("{}.wav", n.rsplit_once('.').map_or(n, |(base, _)| base))
}

fn scan_recorded_tracks(
    music_dir: Option<&Path>,
    sounds_dir: Option<&Path>,
) -> HashMap<MidiTrack, PathBuf> {
    let mut found = HashMap::new();
    let dirs: Vec<&Path> = [music_dir, sounds_dir].into_iter().flatten().collect();
    if dirs.is_empty() {
        return found;
    }
    for track in MidiTrack::ALL {
        'search: for dir in &dirs {
            for name in candidate_recorded_names(track) {
                let p = dir.join(name);
                if p.is_file() {
                    found.insert(track, p);
                    break 'search;
                }
            }
            let p = dir.join(recorded_wav_name(track));
            if p.is_file() {
                found.insert(track, p);
                break 'search;
            }
        }
    }
    found
}

impl AndroidAudioMixer {
    pub fn new(
        pxo: &PxoFile,
        sf2_path: Option<&Path>,
        music_dir: Option<&Path>,
        sounds_dir: Option<&Path>,
        midi_only: bool,
    ) -> Self {
        let mut midi_files = HashMap::new();
        for track in MidiTrack::ALL {
            if let Ok(bytes) = extract_midi(pxo, track) {
                let mut cur = Cursor::new(bytes);
                if let Ok(mf) = MidiFile::new(&mut cur) {
                    midi_files.insert(track, Arc::new(mf));
                }
            }
        }

        let mut wav_sfx = HashMap::new();
        for sfx in WavSfx::ALL {
            if let Ok(bytes) = extract_wav(pxo, sfx) {
                if let Some(decoded) = decode_wav_to_stereo_f32(bytes, OUTPUT_SAMPLE_RATE) {
                    wav_sfx.insert(sfx, Arc::new(decoded));
                }
            }
        }

        let mut has_soundfont = false;
        let sequencer = sf2_path.and_then(|p| {
            let mut f = File::open(p).ok()?;
            let sf = Arc::new(SoundFont::new(&mut f).ok()?);
            let settings = SynthesizerSettings::new(OUTPUT_SAMPLE_RATE as i32);
            let synth = Synthesizer::new(&sf, &settings).ok()?;
            has_soundfont = true;
            Some(MidiFileSequencer::new(synth))
        });

        let recorded_paths = if midi_only {
            HashMap::new()
        } else {
            scan_recorded_tracks(music_dir, sounds_dir)
        };
        let flac_track_count = recorded_paths.len();

        Self {
            inner: Mutex::new(MixerInner {
                sequencer,
                midi_files,
                active_pcm_bgm: None,
                wav_sfx,
                active_sfx: Vec::new(),
                volume: 6.0 / 7.0,
                paused: false,
                bgm_playing: false,
                tmp_left: Vec::new(),
                tmp_right: Vec::new(),
            }),
            bgm_frames_played: AtomicU64::new(0),
            bgm_active: AtomicBool::new(false),
            recorded_paths,
            recorded_cache: Mutex::new(HashMap::new()),
            has_soundfont,
            flac_track_count,
        }
    }

    fn load_recorded_track(&self, track: MidiTrack) -> Option<Arc<Vec<f32>>> {
        if let Ok(cache) = self.recorded_cache.lock() {
            if let Some(hit) = cache.get(&track) {
                return Some(Arc::clone(hit));
            }
        }
        let path = self.recorded_paths.get(&track)?;
        let ext = path
            .extension()
            .and_then(|e| e.to_str())
            .map(|s| s.to_ascii_lowercase())
            .unwrap_or_default();
        let decoded = if ext == "flac" {
            decode_flac_to_stereo_f32(path, OUTPUT_SAMPLE_RATE)?
        } else {
            let bytes = std::fs::read(path).ok()?;
            decode_wav_to_stereo_f32(&bytes, OUTPUT_SAMPLE_RATE)?
        };
        let arc = Arc::new(decoded);
        if let Ok(mut cache) = self.recorded_cache.lock() {
            cache.insert(track, Arc::clone(&arc));
        }
        Some(arc)
    }

    pub fn handle_command(&self, cmd: AudioCommand) {
        let preloaded_pcm = if let AudioCommand::PlayMidi { track, .. } = cmd {
            self.load_recorded_track(track)
        } else {
            None
        };

        let Ok(mut guard) = self.inner.lock() else {
            return;
        };
        match cmd {
            AudioCommand::PlayMidi { track, looping } => {
                if let Some(samples) = preloaded_pcm {
                    if let Some(seq) = guard.sequencer.as_mut() {
                        seq.stop();
                    }
                    guard.active_pcm_bgm = Some(ActivePcmBgm {
                        samples,
                        pos: 0,
                        looping,
                    });
                    guard.bgm_playing = true;
                    guard.paused = false;
                    self.bgm_frames_played.store(0, Ordering::Relaxed);
                } else if let Some(mf) = guard.midi_files.get(&track).cloned() {
                    guard.active_pcm_bgm = None;
                    if let Some(seq) = guard.sequencer.as_mut() {
                        seq.play(&mf, looping);
                    }
                    guard.bgm_playing = true;
                    guard.paused = false;
                    self.bgm_frames_played.store(0, Ordering::Relaxed);
                }
            }
            AudioCommand::PlayWav(sfx) => {
                if let Some(samples) = guard.wav_sfx.get(&sfx).cloned() {
                    guard.active_sfx.push(PlayingSfx { samples, pos: 0 });
                }
            }
            AudioCommand::StopBgm => {
                guard.active_pcm_bgm = None;
                if let Some(seq) = guard.sequencer.as_mut() {
                    seq.stop();
                }
                guard.bgm_playing = false;
                guard.paused = false;
                self.bgm_frames_played.store(0, Ordering::Relaxed);
            }
            AudioCommand::PauseBgm => {
                guard.paused = true;
            }
            AudioCommand::ResumeBgm => {
                guard.paused = false;
            }
            AudioCommand::SetVolume(v) => {
                guard.volume = (v.min(7) as f32) / 7.0;
            }
        }
    }

    /// Render interleaved stereo `i16` samples into `out` (`out.len() / 2` frames).
    pub fn render_i16(&self, out: &mut [i16]) -> usize {
        let n_frames = out.len() / 2;
        if n_frames == 0 {
            return 0;
        }
        let mut mix = vec![0.0f32; n_frames * 2];

        let Ok(mut guard) = self.inner.lock() else {
            out.fill(0);
            return n_frames;
        };

        let vol = guard.volume;
        if guard.bgm_playing && !guard.paused {
            let MixerInner {
                sequencer,
                active_pcm_bgm,
                tmp_left,
                tmp_right,
                ..
            } = &mut *guard;

            if let Some(pcm) = active_pcm_bgm.as_mut() {
                let total_frames = pcm.samples.len() / 2;
                if total_frames > 0 {
                    let mut written = 0;
                    while written < n_frames {
                        let avail = total_frames.saturating_sub(pcm.pos);
                        if avail == 0 {
                            if pcm.looping {
                                pcm.pos = 0;
                                continue;
                            } else {
                                *active_pcm_bgm = None;
                                break;
                            }
                        }
                        let take = avail.min(n_frames - written);
                        for k in 0..take {
                            let si = (pcm.pos + k) * 2;
                            let di = (written + k) * 2;
                            mix[di] += pcm.samples[si] * vol;
                            mix[di + 1] += pcm.samples[si + 1] * vol;
                        }
                        pcm.pos += take;
                        written += take;
                    }
                } else {
                    *active_pcm_bgm = None;
                }
            } else {
                if tmp_left.len() < n_frames {
                    tmp_left.resize(n_frames, 0.0);
                    tmp_right.resize(n_frames, 0.0);
                }
                if let Some(seq) = sequencer.as_mut() {
                    seq.render(&mut tmp_left[..n_frames], &mut tmp_right[..n_frames]);
                    for i in 0..n_frames {
                        mix[i * 2] += tmp_left[i] * vol;
                        mix[i * 2 + 1] += tmp_right[i] * vol;
                    }
                }
            }
            self.bgm_frames_played
                .fetch_add(n_frames as u64, Ordering::Relaxed);
            self.bgm_active.store(true, Ordering::Relaxed);
        } else {
            self.bgm_active.store(false, Ordering::Relaxed);
        }

        let mut i = 0;
        while i < guard.active_sfx.len() {
            let sfx = &mut guard.active_sfx[i];
            let avail_frames = (sfx.samples.len().saturating_sub(sfx.pos)) / 2;
            let count = avail_frames.min(n_frames);
            for f in 0..count {
                mix[f * 2] += sfx.samples[sfx.pos + f * 2] * vol;
                mix[f * 2 + 1] += sfx.samples[sfx.pos + f * 2 + 1] * vol;
            }
            sfx.pos += count * 2;
            if sfx.pos >= sfx.samples.len() {
                guard.active_sfx.swap_remove(i);
            } else {
                i += 1;
            }
        }

        for (dst, &src) in out.iter_mut().take(n_frames * 2).zip(mix.iter()) {
            *dst = (src.clamp(-1.0, 1.0) * 32767.0) as i16;
        }
        n_frames
    }

    pub fn bgm_time_ms(&self) -> Option<f64> {
        if self.bgm_active.load(Ordering::Relaxed) {
            let frames = self.bgm_frames_played.load(Ordering::Relaxed);
            Some((frames as f64 * 1000.0) / (OUTPUT_SAMPLE_RATE as f64))
        } else {
            None
        }
    }
}

fn resample_to_stereo_f32(
    interleaved: &[f32],
    src_ch: usize,
    src_rate: u32,
    dst_rate: u32,
) -> Option<Vec<f32>> {
    let src_frames = interleaved.len() / src_ch.max(1);
    if src_frames == 0 || src_rate == 0 || dst_rate == 0 {
        return None;
    }
    if src_ch == 2 && src_rate == dst_rate {
        return Some(interleaved.to_vec());
    }
    let ratio = (src_rate as f64) / (dst_rate as f64);
    let dst_frames = ((src_frames as f64) / ratio).ceil() as usize;
    let mut out = Vec::with_capacity(dst_frames * 2);
    for i in 0..dst_frames {
        let src_pos = (i as f64) * ratio;
        let idx0 = (src_pos as usize).min(src_frames - 1);
        let idx1 = (idx0 + 1).min(src_frames - 1);
        let frac = (src_pos - (idx0 as f64)) as f32;
        let (l0, r0) = if src_ch == 1 {
            let v = interleaved[idx0];
            (v, v)
        } else {
            (interleaved[idx0 * src_ch], interleaved[idx0 * src_ch + 1])
        };
        let (l1, r1) = if src_ch == 1 {
            let v = interleaved[idx1];
            (v, v)
        } else {
            (interleaved[idx1 * src_ch], interleaved[idx1 * src_ch + 1])
        };
        out.push(l0 + (l1 - l0) * frac);
        out.push(r0 + (r1 - r0) * frac);
    }
    Some(out)
}

fn decode_wav_to_stereo_f32(bytes: &[u8], dst_rate: u32) -> Option<Vec<f32>> {
    let reader = hound::WavReader::new(Cursor::new(bytes)).ok()?;
    let spec = reader.spec();
    let src_ch = spec.channels as usize;
    let src_rate = spec.sample_rate;
    let interleaved: Vec<f32> = match spec.sample_format {
        hound::SampleFormat::Int => {
            let max = ((1i64 << (spec.bits_per_sample - 1)) as f32).max(1.0);
            if spec.bits_per_sample == 8 {
                reader
                    .into_samples::<i8>()
                    .filter_map(|s| s.ok().map(|v| (v as f32) / 128.0))
                    .collect()
            } else {
                reader
                    .into_samples::<i32>()
                    .filter_map(|s| s.ok().map(|v| (v as f32) / max))
                    .collect()
            }
        }
        hound::SampleFormat::Float => reader
            .into_samples::<f32>()
            .filter_map(|s| s.ok())
            .collect(),
    };
    resample_to_stereo_f32(&interleaved, src_ch, src_rate, dst_rate)
}

fn decode_flac_to_stereo_f32(path: &Path, dst_rate: u32) -> Option<Vec<f32>> {
    let mut reader = claxon::FlacReader::open(path).ok()?;
    let info = reader.streaminfo();
    let src_ch = info.channels as usize;
    let src_rate = info.sample_rate;
    let bps = info.bits_per_sample;
    if src_ch == 0 || src_rate == 0 || bps == 0 || bps > 32 {
        return None;
    }
    let scale = 1.0 / ((1i64 << (bps - 1)) as f32);
    let interleaved: Vec<f32> = reader
        .samples()
        .filter_map(|s| s.ok().map(|v| (v as f32) * scale))
        .collect();
    resample_to_stereo_f32(&interleaved, src_ch, src_rate, dst_rate)
}
