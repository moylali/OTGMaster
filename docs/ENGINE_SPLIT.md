# Engine split: modules and contracts as built

The architecture proposal ("Container Master and OTG Master — Final Architecture
Proposal") moves OTG Master's engine into modules a second app can share. This file
records what has been built, milestone by milestone, and the contracts between the
modules. `docs/ENGINE_BASELINE.md` is the reference behaviour each step is checked
against; `docs/BENCHMARK_RUNS.md` holds the hardware runs.

## Modules

| Module | Kind | Holds | Depends on |
|---|---|---|---|
| `:mount-core` | Kotlin/JVM | `core/DocumentSource` and `DocumentHandle` (the tree the provider serves, and an open file of it), `core/MountRegistry` and `MountedTree` (the trees a provider publishes), `core/EngineLog` (where engine code logs), `fs/NoSpaceException`, `block/RawBlockDevice`, `SlicedBlockDevice`, `FileBlockDevice` | nothing |
| `:disk-engine` | Android library | partitions (MBR, GPT), the block cache and read-only guards, VeraCrypt, LUKS and BitLocker, the filesystem drivers (FAT32 through libaums, exFAT, ext, NTFS, APFS), the formatters, `disk/UsbFileDocumentSource`, the restic reader (`backup/restic`: repository, crypto, `ResticFileSystem`; the writer stays in `:app`), LZFSE through libfmos, and `libveracrypt-native.so` with all vendored C | `:mount-core`, `:libaums` (both as API) |
| `:saf-provider` | Android library | `TreeDocumentsProvider`, the abstract DocumentsProvider over a `MountRegistry` (cursors and flags, `DocumentIds`, checked names, `BoundedCalls`, `RootFreeSpace`, proxy descriptors, `ProxyErrors`, and the session safety), with no filesystem code | `:mount-core` (as API) |
| `:file-formats` | Kotlin/JVM | read-only trees and images with no disk-driver code: ZIP (stored, Deflate, ZIP64), ISO 9660, AES Crypt, TAR (plain and gzip), 7z (Commons Compress and XZ for Java), and `dmg/UdifImage`, a DMG as a block device (LZFSE through a decoder passed in) | `:mount-core` (as API) |
| `:app-common` | Android library | Report issue (`FeedbackActivity`, `FeedbackPayload`, `PathMask`, `FeedbackSource`), the system-bar helper, and the lock-protected store (`LockedStore`, `AndroidLockKeys`) both apps save passwords in | |
| `:libaums` | Android library, vendored | USB mass storage, FAT32 (`docs/VENDOR_FIXES.md`) | |
| `:container-app` | Container Master | the file and folder pickers and Open with, the form per format (VeraCrypt, LUKS, AES Crypt, ZIP, ISO, TAR, 7z, DMG, sparse bundle, restic), `ContainerSessions` (its `MountRegistry`; VeraCrypt and LUKS files writable with Read-only mode off), `SafTreeBackend` (restic over a picked folder), `SavedPasswords`, `ContainerDocumentsProvider`, the session service with Lock all and the idle lock, its log and Report issue source; its own release files under `container-app/` | all but `:app` |
| `:app` | OTG Master | USB attach and permission, the UI, backups (restic), recovery, `VeraCryptDocumentProvider` (the manifest entry point, subclassing `TreeDocumentsProvider`) with `OtgMounts`, the harness | all of the above |

Packages kept their names through every move (proposal F1). Native code finds its
callbacks and the classes it constructs by binary name, so a move between Gradle
modules is invisible to it; the keep rules travel with the code they protect
(`mount-core.pro` in the jar, `disk-engine/consumer-rules.pro`).

`:disk-engine` declares the app's four build types by name, so each app variant gets
the native build it had (F2): debug and benchmark compile the libexfat I/O counters and
`ExFatIoStats`, release and minified carry neither.

Engine code logs through `EngineLog`; each app installs a sink. OTG Master's is
`OtgMasterState`, which keeps its wording and its limit on repeated failures. Lines
logged before the sink exists are queued (200) and delivered when it arrives.

## The provider split

The provider is the last large piece in `:app` that Container Master needs. It mixes
three things:

- **SAF serving that any mounted tree needs.** Cursors, projections and flags, the ID
  codec (`DocumentIds`), checked names, ancestry, bounded queries and the last-known
  rows (`BoundedCalls`), root free space read off the binder thread (`RootFreeSpace`),
  proxy descriptors with one thread per drive, errno translation (`ProxyErrors`),
  short reads reported honestly.
- **Session safety that any mounted tree needs.** One lock per drive around every
  filesystem call (libaums has none); open handles tied to the filesystem they were
  opened on, failing with EIO once it is unmounted, formatted or encrypted (review
  finding 7), and not closed onto a filesystem that replaced it; writers registered
  under the lock so a delete sees every open (finding 8); waiting for writers before a
  delete; draining queued callbacks before an unmount; whether a drive is in use, which
  Eject and idle unmount ask.
- **OTG Master policy.** Read grants extended to "Open with" viewers and revoked on
  unmount, the restic backup filesystem served from its own thread (its reads go
  through this provider to another drive), the no-space toast, the launcher icon and
  the strings, the authority.

The first two moved to `:saf-provider`; the third stays in the app. Three steps, each
behaviour-preserving, all three done (`d92baa6`, `443bd5b`, and the move after them):

1. **An open-file handle on `DocumentSource`.** `open(node, write, truncate)` returns a
   handle with `size()`, `read(offset, buffer, length)` returning the bytes actually
   read (0 at end of file), `write`, `flush` and `close`. `UsbFileDocumentSource`
   implements it over `UsbFile` with today's `readInto` semantics. The provider's
   callbacks use the handle, and its rows use `DocumentNode`, so nothing in the provider
   touches `UsbFile` any more.
2. **A registry of mounted trees.** The provider asks a registry instead of
   `OtgMasterState`: the mounted trees in order, one by public ID, and for each its
   name, read-only reason, `DocumentSource`, free space, and a session identity that
   changes with every mount. The identity is what `OpenFile.isLive`, the row cache key
   and `retire` compare today through `System.identityHashCode(drive.fileSystem)` and
   `===`. OTG Master's registry is a view of `OtgMasterState.mountedDrives`.
3. **The move.** An abstract provider in `:saf-provider` holds the SAF serving and the
   session safety and asks its subclass for the registry, the authority, the icon, the
   strings and the policy hooks (a read was served: extend the grant; which thread
   serves a tree's descriptors). `app.fayaz.otgmaster.provider.VeraCryptDocumentProvider`
   stays the manifest entry point (the upgrade contract) as that subclass. Its static
   helpers that the app calls today (`onDrive`, `drainCallbacks`, `driveInUse`,
   `retire`, the grant revocation) stay reachable from the same class.

What each step must show, beyond the full E2E run: the held grant on `BENCH/edge` still
reads the same bytes and is still confined, on the R8 build; the provider E2E cases
(`provider_*`, `eject_*`, `unmount_*`) unchanged; and for step 1, a write through the
Files app or the E2E write cases, followed by the host's filesystem checker, since the
handle carries writes.

As built in step 3: the companion of `TreeDocumentsProvider` holds the process-wide state
and two settable hooks, `mounts` (the registry; an empty one until the app installs its
own) and `failureHook` (called after a failed call under `onDrive` was logged). The
subclass supplies `rootDocumentName`, `rootSummary`, `rootIcon` and `fallbackAuthority`, and
may override `onDocumentServed`. `VeraCryptDocumentProvider`'s companion installs
`OtgMounts` and the no-space hook from its `init`, which runs when the class is first
used, and Android creates the provider at process start, before it serves anything. Its
companion delegates the static API the app and the tests call (`onDrive`, `lockFor`,
`retire`, `drainCallbacks`, `driveInUse`, `awaitWriters`, `openUnderLock`,
`rootIdForDrive`, `rootDocIdForDrive`, `wantsAvailableBytes`, `IDLE_SETTLE_MS`) and keeps
the grant bookkeeping (`revokeExtendedGrants`, `revokeLeftoverGrants`) and
`extendReadGrant`, now its `onDocumentServed`.


## Milestone 2b: the screens in their own process

**Container Master: done.** `MainActivity` and Report issue run in `:ui`; the open
containers, the provider, the session service and the log stay in the default process
behind `EngineProvider`, a non-exported provider whose `call()` takes commands (state,
detect, open, lock, lock all, idle setting, clear log) and returns copies. State changes
are announced on its state URI. The E2E case `ui_killed` kills `:ui` with `kill -9` while
another app holds a descriptor and checks that the reads go on.

**OTG Master: planned, in two steps.** Its mounting is done inside `MainActivity`
(5,019 lines: USB attach and permission, unlock, mount, Eject, Unmount, Format, Encrypt,
recovery), with 147 direct `OtgMasterState` references across `MainActivity.kt`,
`ui/BackupDialogs.kt`, `ui/RecoveryDialog.kt` and `ui/MountBackupButton.kt`. The
activity cannot move to another process while it owns that work, so:

1. **Extract the mount work** into an engine-side coordinator in the default process:
   every operation that changes what is mounted, called by the screen with a request
   and reporting through `OtgMasterState`'s log and drive list, as now. Same process,
   behaviour unchanged; the full E2E suite and a hardware run on the coordinator build.
   **As built** (`engine/MountCoordinator.kt`): the device work of every operation that
   adds or removes a drive. `unlockAndMount` (VeraCrypt, LUKS, BitLocker, APFS: unlock,
   detect, cache, mount, list), `mountPlain`, `mountMtp`, `unlist` and `tearDown` (Unmount
   and each partition of an Eject), `format`, `encrypt` and `repairJournal`. Each lists or
   unlists the drive in `OtgMasterState`, tells the Files app, and logs through
   `OtgMasterState.log`. The screen keeps the guards before an operation (unlock already
   running, partition already mounting) and what it shows after (toasts, highlights,
   shortcuts, saved credentials, the form's candidates), and runs the calls in its own
   scope as before, holding `deviceMutex` across an unlock as before.
   Still in `MainActivity`, for step 2: the USB connections and the form's candidates
   (`openedDevices`, `_deviceCandidates`), probing (`openAndProbeUsb`, `probeQemuDisk`,
   `reprobeHeldDevices`), and the bookkeeping at the end of an unmount that decides whether
   the connection closes or the candidate goes back on the form, and Eject's around it.
   Those are state the screen reads, so they move when the screen reads them across the
   door, not before.
2. **Move the screens to `:ui`** behind an engine door like Container Master's:
   commands (scan, unlock and mount, unmount, eject, format, encrypt, recovery, backups)
   and observed state (drive snapshots, log lines, progress, pending ejects and
   unmounts). Biometric prompts stay in the UI; a secret crosses only for the call.
   Acceptance as the proposal sets it: a Files-app copy from a mounted drive survives
   killing `:ui` mid-copy, byte for byte, and fails on the code before; a hardware
   bigwrite with `:ui` killed mid-run, then the laptop read-back and checkers; the
   held grant and the baseline roots, IDs and columns unchanged.

   **The order step 2 is built in.** Each slice is behaviour-preserving and gets a full
   E2E run, until the last, which moves the process:

   1. *Engine state* (`9cb9237`): the USB connections, the form's candidates and the work in
      flight live in `MountCoordinator`. `onDestroy` leaves them to a successor already up.
   2. *Unmount and Eject* (`78f656b`): `unmount`, `ejectNow`, the busy check and the share
      shortcuts run in the engine. The screen is a `MountCoordinator.Screen` (toast, drives
      changed, devices changed, resumed), installed by the live activity.
   3. *USB attach and probing*: the attach and detach broadcasts, the permission request, the
      probes (`openAndProbeUsb`, `probeQemuDisk`, `reprobeHeldDevices`, re-offers) and auto
      mount's choice of what to mount move to the engine, registered with the application
      context. What the screen keeps: the USB-access hints and the scan warning (as state it
      reads), and the fingerprint prompt in front of saved passwords. Built in four parts:
      3a (`59771bc`) opening and probing a plugged-in drive; 3b (`835e664`) the broadcasts,
      heard by one receiver for the main process, with a detach's engine state dropped
      there (an unplug with no screen up now leaves a disconnected card, where before the
      drive stayed listed over a dead connection); 3c (`96d29e3`) the permission request,
      the stale-connection sweep, re-offers and the emulator disk; 3d (`d798d44`) auto
      mount's choice (`AutoMountChoice`, tested) and its state, which each new screen
      resets as a new activity did; 3e (`5f8a12a`) the USB access setting's gate and its
      hint. What stays in `refreshDevices`: waiting for the screen to be on and asking about
      notifications first, both about the screen.
   4. *The door, in one process*: `OtgEngineProvider` (non-exported, `call()`, as Container
      Master's `EngineProvider`) with the commands above and a state call returning copies:
      drive snapshots (id, titles, filesystem, container tag, capacity, free space, read-only
      reason, hidden-volume state, source device), the form's candidates (device key, name,
      partitions with slot key, label, container type, APFS volume), unlocks in flight, pending
      Ejects and Unmounts, disconnected cards, log lines. A state URI announces changes. The
      screen switches to the door while still in the engine's process, so the switch is
      tested apart from the process move. Keyfiles cross as URIs, readable by the app's uid
      in either process; passwords only inside a call.
      **As built so far:** 4a (`0aad384`) the provider at `${applicationId}.engine` and the
      drive cards read through its `drives` call, as JSON (`SnapshotJson`, tested); 4b
      (`6cc14ad`) the form's drives (`devices`); 4c (`199802e`) Unmount and Eject, with their
      waits for a transfer moved into the engine and the busy dialogs shown while a request
      is pending; 4d (`c54973e`) unlock and mount (`unlock`), whose bookkeeping (saving or
      forgetting credentials, the form's candidates, the connection) is the engine's; 4e
      (`652ce8f`) saved credentials: the engine reads them after the screen's prompt
      (`unlockSaved`) and clears or excludes them, so a saved password never reaches the
      screen. 4f Scan (`scan`, `probe`, `restoreDeferred`): what `refreshDevices` did after
      its two screen gates is the engine's `scan`, from the attached-device list to MTP
      storages, the emulator disk, plain partitions mounted at once and the rest offered.
      The engine reads the Auto mount and read-only settings itself, answers a USB
      permission grant without the screen, and hands auto mount's drives to the screen
      (`Screen.autoMountWanted`) only for the fingerprint prompt. Probes and plain and MTP
      mounts run in the process scope, so a screen closed mid-probe no longer cancels one
      that has opened a drive; drives held behind a closed screen's prompt go back to the
      form instead of being dropped. 4g Format, Encrypt and journal repair (`format`,
      `encrypt`, `dismissOperation`, `repairJournal`): engine jobs in the process scope,
      with their progress (`driveOperation`) and the service's notification kept by the
      engine. Encrypt's password crosses as characters and the engine wipes its copy when
      the job ends; the screen keeps one only when the user asked to offer it to the
      password manager, which needs an activity. 4h the engine's calls to the screen
      (`ScreenRelay`, `ScreenEvent`, tested): what `MountCoordinator.Screen` says is queued
      as events, an events URI announces them, and the screen fetches them
      (`screenEvents`) and handles them in order on its main thread. The live screen
      attaches with a token of its own (`attachScreen`, `detachScreen`), so an old
      instance's detach leaves its successor attached, and reports whether it is in front
      (`screenResumed`). The detach callback is gone: all it reset was the engine's own
      wait clock. The log pane is fed the same way: every line, the screen's own sent
      through the door (`log`), is recorded by the engine and comes back as an event, so
      lines keep the order they were logged in. 4i the mount request the benchmark and
      the E2E cases call (`OtgMasterState.mountRequest`): the engine installs it in the main
      process and answers it through the form's unlock path, with the re-probe of held
      connections before it; it no longer needs an activity alive. Left before slice 6:
      every read of
      `OtgMasterState`, the engine's lists or the preferences the engine writes
      (SharedPreferences do not stay in step across processes).
   5. *Backups and recovery* through the door: the backup dialogs, Manage backups and the
      recovery dialog read `JobStore` and `OtgMasterState` today. 5a the recovery dialog
      (`RecoveryJobs`, `RecoveryJson`, tested): the engine opens a session by drive id, scans,
      makes the previews (PNG) and copies the chosen files to the folder the dialog picked;
      the dialog polls its state and the list through the door (`recoveryStart`,
      `recoveryState`, `recoveryFiles`, `recoveryThumbnail`, `recoveryCopy`, `recoveryCancel`,
      `recoveryClose`). The drive card asks the snapshot (`canRecover`), not the drive.
      5b the backups (`BackupDoor`, `BackupJson`, tested; `BackupClient` on the screen side):
      Manage backups, the drive's Backups and Back up dialogs, the progress, due and
      recreate dialogs, the bell, Mount backup and the main screen's backup hooks read one
      `BackupDoor.State` (jobs, runs, prompts, snapshot counts, which jobs lack a password,
      a backup just mounted), read again when the engine announces a change on `backupsUri`.
      They act by job id: run, verify, restore the latest, recreate, cancel, delay, snooze,
      relink, remove, and the setup form's checks and create. What reads a drive or a
      repository (mount, the password checks, Select existing, the target checks) runs in
      the engine on the caller's thread, and the screens call it off their main thread. A
      backup password crosses as a char array and is cleared on both sides; Show password
      still makes the String the dialog displays. Left for the direct reads below: the log
      lines the screens write themselves.
      5c the screen's direct reads. The engine installs the hooks MainActivity installed
      while it was alive (onMountedChanged: the service, grant revocation, disconnected
      cards; unmountAllRequest; detachRequest; leftover grants). The drive cards act on
      snapshots and ids, and DriveSnapshot says why Format or Encrypt is not offered.
      Free space and the suggested label are door calls. What else the screen watches
      (unlocking partitions, the devices' change count, the USB hint, a Format or Encrypt,
      waiting Unmounts and Ejects, disconnected cards, a running benchmark) is one
      `ScreenState`, re-read when the engine announces it on `screenStateUri`. These are
      Compose states in the engine, and a process with no screen sends no apply
      notifications, so the engine registers a global write observer that sends them.
      A new screen's takeover, a USB attach, Scan's clearing of ejected devices and
      dismissing a disconnected card are door calls. 5d: Auto mount, Read-only mode and
      each partition's read-only choice are written by the engine in its process and set
      through the door (preferences do not stay in step across processes). 5e: the
      session credentials that pre-fill the unlock form. ScreenState says only which
      partition of each device has them; the form's copy is fetched through the door when
      that changes, with the password as a char array that the screen clears. Quick
      unlock asks ScreenState, not the map. **Open, for the owner:** the alternative keeps
      the password in the engine alone ("unlock with this session's password", with no
      pre-filled field), which changes the form.
   6. *The process*: `MainActivity`, its dialogs and Report issue get `android:process=":ui"`;
      the provider, the services, the receivers and the benchmark stay in the default
      process. Then the acceptance tests above.
      **Keep the engine's process awake.** Found on the OnePlus 7 (2026-11-28): the mount
      request's broadcast started the process with no screen, and Android's cached-app
      freezer froze it about ten seconds into a LUKS1 key derivation ("freezing 20242"). It
      sat frozen until a screen opened four minutes later, because MountedDriveService starts
      only once a drive has mounted. After the split, every unlock the form starts runs in
      a process with no activity of its own. A door call holds the provider only for the
      call, so between calls the engine can drop to cached and freeze mid-unlock. So the
      screen binds a service in the engine process for as long as it is alive, which gives
      the engine the screen's importance. MountedDriveService (or a foreground notice) is
      also held while an unlock, Format, Encrypt or backup runs with no screen.
