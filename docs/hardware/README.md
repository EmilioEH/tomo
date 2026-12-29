# Stage 1 Hardware Results — Guide

This folder holds real measurements from the Galaxy Z Fold 8 and M-VAVE FM-1 (`fold8-results.md` once Stage 1 runs).

## How to read a shared Stage 1 result

| Field | What it tells us |
|---|---|
| `usbName` | The USB MIDI product name Android reports (for example `FoMni FM-1`, `Melodee FM-1`, or `Felucca`). |
| `shortIdentity` | Reply to the short `0x11` identity query (`F0 00 32 45 00 00 00 40 7F F7`). |
| `fullIdentity` | Reply to the full `0x11` query when the short answer ends in three digits (for example `FM-1_8000501`). `null` means the firmware did not answer within 500 ms. |
| `portOpenMs` | Milliseconds from calling `MidiManager.openDevice()` until input/output ports were open. |
| `clockSendJitterMsP95` | 95th-percentile timing error (ms) when scheduling `0xF8` clock ticks through Android's MIDI byte stream. |
| `notes` | Plain observations (for example, chip not reported in bytes `24..26`, silence after full query, or stream loss). |

Compare the Stage 1 numbers against **"What Stage 1 decides"** in [`docs/plans/2026-12-29-tomo-build-plan.md`](../plans/2026-12-29-tomo-build-plan.md):
- If USB MIDI or USB audio does not appear through Android's standard APIs (`MidiManager`, `AudioRecord`, `AudioTrack`), stop FM-1 work and tell Emilio — never fall back to raw `UsbManager`.
- More than 1 dropout in 10 minutes while folding/unfolding triggers C25 (C++/Oboe) before the looper.
- Delay variation > 5 ms between runs promotes tap-along calibration (C11) into first-time setup.
- Clock drift > 1,500 ppm widens the adaptive resampler range in C9.
- Unknown identity strings get added to the technical brief and A4.

## What may go in this public repo

**Allowed:**
- Firmware USB product name and identity reply bytes/strings (`FM-1_800`, `FM-1_8000501`, etc.).
- Timing, delay, drift (ppm), jitter (ms), and dropout counts.
- `ActivityManager.getMemoryClass()` and window sizes in `dp` for Cover Screen and Unfolded.
- Plain pass/fail notes on audio routing and folding continuity.

**Do NOT commit:**
- Device serial numbers, Android IDs, IMEIs, or Bluetooth/MAC addresses.
- Account names, emails, or personal file paths.
- Real voice/music recordings.
- Signing keys, passwords, or tokens.
