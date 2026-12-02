# FitTrack workout plans

A workout plan is a JSON document. It describes all seven weekdays, each with its own name, its
type and its exercises. The app reads a plan with the system file picker or from a share, keeps it
as a pending submission and uses it only after an approval.

- [The format](#the-format)
- [A complete example](#a-complete-example)
- [Validation](#validation)
- [Import, review and approval](#import-review-and-approval)
- [Versions and effective dates](#versions-and-effective-dates)
- [The plan of a date](#the-plan-of-a-date)
- [Export](#export)

Related documents: [Features](FEATURES.md) · [Architecture](ARCHITECTURE.md) ·
[Privacy](PRIVACY.md)

## The format

The document has three members at the root and one object per weekday.

| Member | Type | Required | Meaning |
| --- | --- | --- | --- |
| `format` | string | yes | Always `fittrack-workout`. A document with another identifier was not written for FitTrack. |
| `version` | number | yes | The schema version of the document. This build reads version `1`. |
| `plan` | object | yes | The plan itself. |

| Member of `plan` | Type | Required | Meaning |
| --- | --- | --- | --- |
| `name` | string | yes | The name of the plan, at most 120 characters. |
| `description` | string | no | A short description, at most 1,000 characters. |
| `durationWeeks` | number | yes | The length of the programme, 1 to 104 weeks. |
| `days` | array | yes | The weekdays of the plan. All seven have to be present. |

| Member of a day | Type | Required | Meaning |
| --- | --- | --- | --- |
| `day` | string | yes | The weekday: `MONDAY` to `SUNDAY`. |
| `name` | string | no | The name of the day, at most 80 characters. |
| `type` | string | yes | `EXERCISE` or `REST`. |
| `exercises` | array | yes | The exercises of the day. A `REST` day must not list any. |

| Member of an exercise | Type | Required | Meaning |
| --- | --- | --- | --- |
| `id` | string | yes | The identifier of the exercise, at most 64 characters. Lowercase letters, digits and dashes, for example `push-ups`. |
| `name` | string | yes | The name of the exercise, at most 80 characters. |
| `description` | string | no | A short note about the exercise, at most 1,000 characters. |
| `sets` | number | no | The number of sets, 1 to 100. |
| `reps` | number | no | The repetitions per set, 1 to 1,000. |
| `durationSeconds` | number | no | The duration of a set in seconds, 1 to 86,400. |
| `restSeconds` | number | no | The rest after an exercise in seconds, 0 to 3,600. |
| `order` | number | no | The position of the exercise in the day, one based. |
| `progression` | array | no | The changes between the weeks of the programme. |

An exercise uses either `reps` or `durationSeconds`, never both. A progression step has a
`fromWeek` (required, 1 to `durationWeeks`), an optional `toWeek` (from `fromWeek` to
`durationWeeks`) and a target of `sets`, `reps` or `durationSeconds`. The steps of a progression
must not overlap.

## A complete example

```json
{
  "format": "fittrack-workout",
  "version": 1,
  "plan": {
    "name": "Push / Pull",
    "description": "Four days a week",
    "durationWeeks": 8,
    "days": [
      {
        "day": "MONDAY",
        "name": "Push",
        "type": "EXERCISE",
        "exercises": [
          {
            "id": "push-ups",
            "name": "Push-ups",
            "sets": 3,
            "reps": 12,
            "restSeconds": 60,
            "order": 1,
            "progression": [{ "fromWeek": 1, "toWeek": 8, "reps": 16 }]
          }
        ]
      },
      { "day": "TUESDAY", "name": "Pull", "type": "EXERCISE",
        "exercises": [
          { "id": "pull-ups", "name": "Pull-ups", "sets": 3, "reps": 8, "order": 1 }
        ] },
      { "day": "WEDNESDAY", "name": "Legs", "type": "EXERCISE",
        "exercises": [
          { "id": "squats", "name": "Bodyweight squats", "sets": 3, "reps": 15, "order": 1 }
        ] },
      { "day": "THURSDAY", "name": "Mobility", "type": "REST", "exercises": [] },
      { "day": "FRIDAY", "name": "Full Body", "type": "EXERCISE",
        "exercises": [
          { "id": "burpees", "name": "Burpees", "sets": 3, "reps": 10, "order": 1 }
        ] },
      { "day": "SATURDAY", "name": "Skill", "type": "EXERCISE",
        "exercises": [
          { "id": "handstands", "name": "Handstand holds", "sets": 3, "durationSeconds": 30, "order": 1 }
        ] },
      { "day": "SUNDAY", "name": "Full Rest", "type": "REST", "exercises": [] }
    ]
  }
}
```

This example is the example of the [README](../README.md) as well, and the automated test
`ReadmePlanExampleTest` parses it with the same parser that an import uses.

## Validation

A document is rejected as a whole when the format identifier or the schema version does not
match, when a required member is missing, when a value has the wrong type or when the programme is
inconsistent. Unknown members are rejected instead of being dropped, so an import can never lose
data silently.

The document is rejected when:

- the file is larger than 512 KiB,
- the root is not an object, or `format`, `version` or `plan` is missing,
- `format` is not `fittrack-workout`, or `version` is not `1`,
- a required member is missing, empty or has the wrong type,
- a value is outside of its allowed range,
- a member is not part of the format,
- a weekday is defined twice, or a weekday is not one of `MONDAY` to `SUNDAY`,
- the plan does not describe **all seven weekdays**. A missing weekday is an error and not a rest
  day, so an incomplete plan can never hide a training day,
- the plan has no `EXERCISE` day at all,
- a `REST` day lists exercises, or an `EXERCISE` day lists none,
- an exercise uses `reps` and `durationSeconds` at the same time, or has no target at all,
- an exercise identifier is not unique in its day, or its `order` is not unique in its day,
- the weeks of a progression overlap, or a week lies outside of the programme.

Every problem of the document is reported at once, so a file that is almost correct does not have
to be fixed one error at a time.

The plan editor and the JSON parser share the same rules (`WorkoutPlanRules`), so a plan that the
editor accepts is a valid document and a document that the parser accepts is a plan that the
editor can save.

## Import, review and approval

| Step | What happens |
| --- | --- |
| Import | The document is validated. A valid plan becomes a pending submission, an invalid one is reported with every problem of the document. |
| Review | The pending submission shows the plan, its days and its exercises. It can be rejected, or approved with an effective start date. A document that could not be read can be removed. |
| Approval | A new plan version is stored with its effective start and end date. The previous version keeps the days before that date. |
| Use | A date resolves to the version that was effective on that date. A date before the first approval keeps the built-in programme. |
| History | The plan of a finished day is captured as a snapshot, so a later approval cannot change what that day prescribed. |

A plan can reach FitTrack in two ways, and both end in the same submission pipeline:

- **The file picker.** The plan file is chosen from the device.
- **The share sheet.** A plan document is shared into FitTrack from another app.

The same document can never wait twice: a waiting submission carries the hash of its content in a
unique column.

## Versions and effective dates

- Every approval stores a **new version** of the plan. A version is immutable once it is written.
- A version covers the day it starts and every day up to and including the day it ends. Two
  versions can therefore never cover the same day, and the timeline can never have a gap.
- When a new version starts, the version that ran before it is closed the day before. A version
  that starts later than the new one is dropped, because the new version takes over before it
  ever started.
- The effective start date must not lie in the past. The user chooses today or a later day.
- The programme week of a date is counted from the first version of the plan, so a plan that is
  edited halfway keeps counting the weeks of the original programme. The week never leaves the
  configured programme duration.

## The plan of a date

The plan of a date is the only schedule of that date, and the rules that decide it are described
in [Features](FEATURES.md). In short:

- A date that a stored plan version covers is decided by that version.
- A date before the first approval is decided by the legacy weekly schedule of the built-in
  programme, so the history of the v1 installation keeps working unchanged.
- The built-in programme is a plan like every other plan. Its Sunday full rest day is data of the
  programme and not a rule that lives outside of it.
- A version that was stored before the rule that every plan defines all seven weekdays keeps the
  rest day that it always had, and the app reports the missing weekday on the plan screen
  instead of hiding it.
- There is no manual schedule in the app. The setup asks for the step goal and the permission, and
  the Week screen shows the plan of every date as a read-only history.

A custom plan decides on its own which of its days carry exercises. A plan may prescribe Sunday
exercises and may prescribe a Sunday rest day.

The daily step goal applies to every calendar day, including the rest days of a plan. On an
exercise day of a plan the step goal and every prescribed exercise of that date have to be
reached; on a rest day the step goal is enough.

## Export

The active plan is exported through the system file picker. The written file is a document of the
same format, written in a stable order, so it can be imported again without a change.
