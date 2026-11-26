### Git Commit Policy — FitTrack

Use meaningful, reasonably frequent commits throughout implementation.

1. Create a commit whenever a logically independent feature component or implementation milestone is successfully completed and verified.
2. Prefer approximately 3–5 meaningful commits for a substantial feature, depending on its actual complexity. This is a guideline, not a quota.
3. Each commit should represent a coherent, working improvement, such as:
   - Data model and persistence.
   - Interactive UI implementation.
   - Business logic integration.
   - Tests and regression protection.
4. Run the relevant tests and checks before committing each milestone.
5. Use clear, descriptive commit messages.
6. Do not commit broken, incomplete, temporary, generated, or unrelated changes.
7. Do not create artificial commits merely to increase GitHub contribution activity.
8. Push completed milestone commits together when the feature is ready, unless explicitly instructed otherwise.
9. Never amend, rewrite, reset, or delete existing commits.
10. Report each commit hash, message, included files, and verification results.

The priority is a clean, understandable development history with independently verified progress — not maximizing commit count.

### Exercise Completion History Compatibility

- The Room v4 migration creates exercise-completion storage without backfilling historical rows.
- `exercise_tracking_start_epoch_day` is written once on the first post-update launch.
- Longest-streak evaluation must wait until the exercise-tracking boundary is initialized and resolved; an uninitialized boundary must never be treated as legacy classification data.
- Untracked dates before that boundary retain the legacy step-only completion result.
- Recording any exercise on a legacy date opts that date into the explicit workout rules.
- Dates on or after the boundary require both the step goal and every prescribed exercise for Exercise days; Rest days require only the step goal.
- Never infer exercise completion from steps, fabricate historical check-offs, or lower the stored longest-streak high-water mark.
