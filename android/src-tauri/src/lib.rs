//! Aura for Android. Preserves the exact Aura HUD (`frontend/`) and adds
//! native phone plugins (voice, brain, pilot + show numbers, commands, updates, extras).

use tauri::plugin::{Builder, TauriPlugin};
use tauri::Runtime;

fn voice<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("ultronvoice")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("com.aura.assistant", "VoicePlugin")?;
            Ok(())
        })
        .build()
}

/// The phone's own brain: Gemma on the phone, Keystore vault, and AI cloud routes.
fn brain<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("ultronbrain")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("com.aura.assistant", "BrainPlugin")?;
            Ok(())
        })
        .build()
}

/// Pilot: reads screen, Show Numbers overlay, and taps in other apps once Accessibility is on.
fn pilot<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("ultronpilot")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("com.aura.assistant", "PilotPlugin")?;
            Ok(())
        })
        .build()
}

/// Instant commands that need no AI: open an app, alarms, timers, music, volume, flashlight.
fn command<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("ultroncommand")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("com.aura.assistant", "CommandPlugin")?;
            Ok(())
        })
        .build()
}

/// Verified GitHub Releases updates for com.aura.assistant.
fn update<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("ultronupdate")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("com.aura.assistant", "UpdatePlugin")?;
            Ok(())
        })
        .build()
}

/// Aura extras: ROLE_ASSISTANT, floating orb overlay, Show Numbers, notifications, background tasks.
fn extras<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("auraextras")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("com.aura.assistant", "AuraExtrasPlugin")?;
            Ok(())
        })
        .build()
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(voice())
        .plugin(brain())
        .plugin(pilot())
        .plugin(command())
        .plugin(update())
        .plugin(extras())
        .run(tauri::generate_context!())
        .expect("error while running Aura");
}
