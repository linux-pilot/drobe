# CLAUDE.md

Build the **Drobe** app described in `OUTFIT_APP.md`. Read it fully before you start.

## Main rule: do not stop until the whole app is built
- Do all phases (1 to 6) in one run. After a phase passes, start the next one immediately.
- Do not ask for approval, opinions or "should I continue?".
- Do not send progress questions. Give one report at the end.
- If a choice is not in the spec, select the simplest safe option. Record it in `NOTES.md`.
- If something fails, find the root cause and fix it. Try a different method if necessary.
- If one task is blocked, record it in `NOTES.md` and continue with all other work.

## Emergency: the only reasons to interrupt the user
- An action can delete or overwrite the user's data or files outside this project.
- An action needs money, a password, a key or an account.
- An action publishes something (push, release, upload).
- A security problem (for example, a secret found in the repo).
- No work at all can continue without the user.

## Ponytail
Use the ponytail skills wherever they help.

| When | Command |
|---|---|
| Start of each session | `/ponytail full` |
| After each phase, before commit | `/ponytail-review`, then fix the findings |
| After phase 5 | `/ponytail-audit`, then fix the findings |
| Before the final report | `/ponytail-debt`, copy the list into `NOTES.md` |

If the plugin is not installed, do not stop. Obey these rules by hand: YAGNI, standard library first, native feature second, fewest files, delete before you add.

Never remove input validation, data-loss protection, security or accessibility to make code shorter.

## Work loop for each phase
1. Build the phase.
2. Run `./gradlew assembleDebug test`. It must pass.
3. If an emulator or phone is available, check the "Done when" line. If not, record "not checked on device" in `NOTES.md`. Never report it as passed.
4. Run `/ponytail-review`.
5. Commit locally. Update the phase status in `NOTES.md`.

On a new session, read `NOTES.md` and continue from the last phase.

## Release (phase 6)
Prepare the signing config (read values from environment variables), README, MIT license and release steps. Do not create passwords, push or publish. The user does that.

## Final report
What works, what was not checked, and what the user must do. Keep it short.