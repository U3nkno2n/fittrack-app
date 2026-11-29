package com.fittrack.app.data

import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import com.fittrack.app.domain.ApprovalDecision
import com.fittrack.app.domain.ApprovalOutcome
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.DismissOutcome
import com.fittrack.app.domain.ExercisePrescription
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.PlanDay
import com.fittrack.app.domain.PlanExercise
import com.fittrack.app.domain.PlanVersion
import com.fittrack.app.domain.ProgressionStep
import com.fittrack.app.domain.RejectionOutcome
import com.fittrack.app.domain.SnapshotExercise
import com.fittrack.app.domain.SubmissionOutcome
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutExercise
import com.fittrack.app.domain.WorkoutPlanCatalogue
import com.fittrack.app.domain.WorkoutPlanApproval
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanEditor
import com.fittrack.app.domain.WorkoutPlanJson
import com.fittrack.app.domain.WorkoutPlanParseResult
import com.fittrack.app.domain.WorkoutPlanResolver
import com.fittrack.app.domain.WorkoutPlanSource
import com.fittrack.app.domain.WorkoutPlanTimeline
import com.fittrack.app.domain.WorkoutSnapshot
import com.fittrack.app.domain.WorkoutTimeUnit
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Stores the versioned workout plans, the pending submissions and the historical workout
 * snapshots.
 *
 * Every write that changes the active plan runs in one transaction, so a rejected or invalid
 * submission can never leave the app in a half applied state.
 */
class WorkoutPlanRepository(private val database: AppDatabase) {
    private val planDao = database.workoutPlanDao()
    private val submissionDao = database.pendingWorkoutSubmissionDao()
    private val snapshotDao = database.workoutSnapshotDao()
    private val dailyDao = database.dailyActivityDao()
    private val scheduleDao = database.weeklyScheduleDao()
    private val exerciseCompletionDao = database.exerciseCompletionDao()

    val catalogueFlow: Flow<WorkoutPlanCatalogue> = combineFlows(
        planDao.observeVersions(),
        planDao.observeDays(),
        planDao.observeExercises(),
        planDao.observeProgression(),
        snapshotDao.observeSnapshots(),
        snapshotDao.observeSnapshotExercises()
    ) { versions, days, exercises, progression, snapshots, snapshotExercises ->
        buildCatalogue(versions, days, exercises, progression, snapshots, snapshotExercises)
    }

    val pendingFlow: Flow<List<PendingSubmission>> = submissionDao.observePending().map { rows ->
        rows.map { it.toDomain() }
    }

    /**
     * The single pipeline of both submission routes.
     *
     * The document is parsed away from the main thread, received as a pending submission and
     * then validated. A plan never becomes active here.
     */
    suspend fun submit(
        text: String,
        source: WorkoutPlanSource,
        sourceName: String?,
        now: Long = System.currentTimeMillis()
    ): SubmissionOutcome {
        val parsed = withContext(Dispatchers.IO) { WorkoutPlanJson.parse(text) }
        val fingerprint = when (parsed) {
            is WorkoutPlanParseResult.Valid -> WorkoutPlanJson.fingerprint(parsed.plan)
            is WorkoutPlanParseResult.Invalid -> WorkoutPlanJson.textFingerprint(text)
        }
        val received = receive(
            fingerprint = fingerprint,
            source = source,
            sourceName = sourceName,
            submittedAt = now
        )
        if (received is SubmissionOutcome.Stored && received.duplicate) return received
        val submissionId = (received as SubmissionOutcome.Stored).submission.submissionId
        return try {
            database.withTransaction {
                when (parsed) {
                    is WorkoutPlanParseResult.Valid -> {
                        val plan = parsed.plan
                        submissionDao.upsert(
                            submissionDao.get(submissionId)!!.copy(
                                planName = plan.name,
                                description = plan.description,
                                durationWeeks = plan.durationWeeks,
                                status = SubmissionStatus.PENDING_VALID.name,
                                validationError = null,
                                payloadJson = WorkoutPlanJson.canonicalJson(plan)
                            )
                        )
                        SubmissionOutcome.Stored(submissionDao.get(submissionId)!!.toDomain())
                    }

                    is WorkoutPlanParseResult.Invalid -> {
                        submissionDao.upsert(
                            submissionDao.get(submissionId)!!.copy(
                                status = SubmissionStatus.PENDING_INVALID.name,
                                validationError = parsed.errors.joinToString("\n")
                            )
                        )
                        SubmissionOutcome.Stored(submissionDao.get(submissionId)!!.toDomain())
                    }
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            SubmissionOutcome.Failed(
                listOf("The plan could not be stored: ${error.message ?: "the database refused the write"}.")
            )
        }
    }

    /**
     * Stores the document as a received submission.
     *
     * The content hash of a waiting submission is unique, so the same document can never be
     * stored twice, not even when two imports arrive at the same time.
     */
    private suspend fun receive(
        fingerprint: String,
        source: WorkoutPlanSource,
        sourceName: String?,
        submittedAt: Long
    ): SubmissionOutcome = try {
        database.withTransaction {
            val existing = submissionDao.findPendingByHash(fingerprint)
            if (existing != null) {
                return@withTransaction SubmissionOutcome.Stored(existing.toDomain(), duplicate = true)
            }
            val row = PendingWorkoutSubmissionEntity(
                submissionId = UUID.randomUUID().toString(),
                planName = sourceName ?: "Unreadable plan",
                description = null,
                durationWeeks = 0,
                source = source.name,
                sourceName = sourceName,
                submittedAt = submittedAt,
                status = SubmissionStatus.RECEIVED.name,
                validationError = null,
                payloadJson = null,
                contentHash = fingerprint,
                pendingHash = fingerprint
            )
            try {
                submissionDao.upsert(row)
                SubmissionOutcome.Stored(row.toDomain())
            } catch (error: SQLiteException) {
                val duplicate = submissionDao.findPendingByHash(fingerprint)
                if (duplicate == null) throw error
                SubmissionOutcome.Stored(duplicate.toDomain(), duplicate = true)
            }
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Throwable) {
        SubmissionOutcome.Failed(
            listOf("The plan could not be stored: ${error.message ?: "the database refused the write"}.")
        )
    }

    /**
     * Approves a pending submission.
     *
     * The new plan version becomes effective on [effectiveStart]. Every version that is still
     * open is closed the day before, so the timeline never has an overlap or a gap.
     */
    suspend fun approve(
        submissionId: String,
        effectiveStart: LocalDate,
        today: LocalDate
    ): ApprovalOutcome {
        val submission = submissionDao.get(submissionId)?.toDomain()
        val decision = WorkoutPlanApproval.decide(submission, effectiveStart, today)
        if (decision is ApprovalDecision.Rejected) {
            return ApprovalOutcome.Failed(decision.reason)
        }
        val plan = (decision as ApprovalDecision.Approved).plan

        return try {
            database.withTransaction {
                val planId = UUID.randomUUID().toString()
                val versionId = UUID.randomUUID().toString()
                val conflict = conflictReason(
                    effectiveStart = effectiveStart,
                    newVersion = PlanVersion(
                        versionId = versionId,
                        planId = planId,
                        versionNumber = 1,
                        name = plan.name,
                        description = plan.description,
                        durationWeeks = plan.durationWeeks,
                        effectiveStart = effectiveStart,
                        effectiveEnd = null,
                        source = "IMPORT",
                        createdAt = System.currentTimeMillis()
                    )
                )
                if (conflict != null) return@withTransaction ApprovalOutcome.Failed(conflict)
                planDao.upsertPlan(
                    WorkoutPlanEntity(
                        planId = planId,
                        origin = "IMPORT",
                        createdAt = System.currentTimeMillis()
                    )
                )
                writeVersion(
                    versionId = versionId,
                    planId = planId,
                    versionNumber = 1,
                    definition = plan,
                    effectiveStart = effectiveStart,
                    source = "IMPORT"
                )
                closePreviousVersions(effectiveStart, versionId)
                submissionDao.updateStatusAndRelease(submissionId, SubmissionStatus.APPROVED.name)
                ApprovalOutcome.Approved(versionId)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            ApprovalOutcome.Failed(
                "The plan could not be activated: ${error.message ?: "the database refused the write"}."
            )
        }
    }

    /**
     * Rejects a pending submission. The active plan stays exactly as it was.
     *
     * Only a submission that still waits for the user can be rejected. An approved submission
     * keeps its approval.
     */
    suspend fun reject(submissionId: String): RejectionOutcome {
        val submission = submissionDao.get(submissionId)?.toDomain()
            ?: return RejectionOutcome.Failed("This submission no longer exists.")
        return when (submission.status) {
            SubmissionStatus.PENDING_VALID, SubmissionStatus.PENDING_INVALID -> try {
                submissionDao.updateStatusAndRelease(submissionId, SubmissionStatus.REJECTED.name)
                RejectionOutcome.Rejected
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                RejectionOutcome.Failed("The submission could not be rejected: ${error.message ?: "unknown error"}.")
            }

            SubmissionStatus.APPROVED -> RejectionOutcome.Failed(
                "This submission was already approved and cannot be rejected."
            )

            SubmissionStatus.REJECTED -> RejectionOutcome.Failed("This submission was already rejected.")
            SubmissionStatus.RECEIVED -> RejectionOutcome.Failed("This submission is still being checked.")
        }
    }

    /**
     * Removes a submission that cannot be used.
     *
     * An invalid document and a document that is still being checked can be dismissed, so no
     * broken document stays in the list of the pending submissions forever.
     */
    suspend fun dismiss(submissionId: String): DismissOutcome {
        val submission = submissionDao.get(submissionId)?.toDomain()
            ?: return DismissOutcome.Failed("This submission no longer exists.")
        if (submission.status != SubmissionStatus.PENDING_INVALID &&
            submission.status != SubmissionStatus.RECEIVED
        ) {
            return DismissOutcome.Failed("Only a submission that was not read can be dismissed.")
        }
        return try {
            submissionDao.delete(submissionId)
            DismissOutcome.Dismissed
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            DismissOutcome.Failed("The submission could not be removed: ${error.message ?: "unknown error"}.")
        }
    }

    /**
     * Saves an edited plan as a new version.
     *
     * When [basePlanId] is set the new version belongs to the same plan, so the programme week
     * continues. Otherwise a new plan is started. [baseDefinition] is the definition the draft
     * was built from, so a renamed exercise keeps its check-offs.
     */
    suspend fun saveEditedPlan(
        definition: WorkoutPlanDefinition,
        effectiveStart: LocalDate,
        today: LocalDate,
        basePlanId: String? = null,
        baseDefinition: WorkoutPlanDefinition? = null
    ): ApprovalOutcome {
        WorkoutPlanTimeline.rejectionReason(effectiveStart, today)?.let { reason ->
            return ApprovalOutcome.Failed(reason)
        }
        val validationErrors = withContext(Dispatchers.IO) { WorkoutPlanEditor.validate(definition) }
        if (validationErrors.isNotEmpty()) {
            return ApprovalOutcome.Failed(validationErrors.first())
        }
        return try {
            database.withTransaction {
                val planId = basePlanId ?: UUID.randomUUID().toString()
                if (basePlanId != null && planDao.plan(basePlanId) == null) {
                    return@withTransaction ApprovalOutcome.Failed(
                        "The plan this version belongs to no longer exists."
                    )
                }
                val versionId = UUID.randomUUID().toString()
                if (basePlanId == null) {
                    planDao.upsertPlan(
                        WorkoutPlanEntity(
                            planId = planId,
                            origin = "EDITOR",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                val versionNumber = planDao.versionsOfPlan(planId)
                    .maxOfOrNull { it.versionNumber }
                    ?.plus(1) ?: 1
                val conflict = conflictReason(
                    effectiveStart = effectiveStart,
                    newVersion = PlanVersion(
                        versionId = versionId,
                        planId = planId,
                        versionNumber = versionNumber,
                        name = definition.name,
                        description = definition.description,
                        durationWeeks = definition.durationWeeks,
                        effectiveStart = effectiveStart,
                        effectiveEnd = null,
                        source = "EDITOR",
                        createdAt = System.currentTimeMillis()
                    )
                )
                if (conflict != null) return@withTransaction ApprovalOutcome.Failed(conflict)
                writeVersion(
                    versionId = versionId,
                    planId = planId,
                    versionNumber = versionNumber,
                    definition = definition,
                    effectiveStart = effectiveStart,
                    source = "EDITOR"
                )
                closePreviousVersions(effectiveStart, versionId)
                migrateRenamedCompletions(
                    oldDefinition = baseDefinition,
                    newDefinition = definition,
                    from = effectiveStart,
                    to = today
                )
                ApprovalOutcome.Approved(versionId)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            ApprovalOutcome.Failed(
                "The plan could not be saved: ${error.message ?: "the database refused the write"}."
            )
        }
    }

    /**
     * The reason why a new version would cover a day that another version already covers.
     *
     * The check runs before anything is written, so a conflicting version never reaches the
     * database.
     */
    private suspend fun conflictReason(
        effectiveStart: LocalDate,
        newVersion: PlanVersion
    ): String? {
        val existing = planDao.activeVersions().map { it.toDomain() }
        val prospective = WorkoutPlanTimeline.versionsAfter(
            versions = existing,
            effectiveStart = effectiveStart,
            newVersionId = newVersion.versionId
        ) + newVersion
        return WorkoutPlanTimeline.overlapReason(prospective)
    }

    /**
     * Writes the prescription of a past date into the snapshot table.
     *
     * The snapshot is written once and never rewritten. Only dates that are already in the past
     * are captured. Today is not a snapshot, it is resolved through the version timeline, so an
     * approval that starts today changes what today prescribes while every earlier day keeps
     * the plan it was trained with.
     */
    internal suspend fun captureSnapshotLocked(date: LocalDate, today: LocalDate) {
        if (!date.isBefore(today)) return
        val epochDay = date.toEpochDay()
        if (snapshotDao.get(epochDay) != null) return
        val catalogue = loadCatalogue()
        val legacySchedule = loadLegacySchedule()
        val resolver = WorkoutPlanResolver(catalogue, legacySchedule, today)
        val override = dailyDao.getByDay(epochDay)?.dayTypeOverride?.toDayTypeOrNull()
        val plan = resolver.resolve(date, override)
        snapshotDao.upsert(
            WorkoutSnapshotEntity(
                dateEpochDay = epochDay,
                versionId = plan.versionId,
                planId = plan.versionId?.let { catalogue.version(it)?.planId },
                dayType = plan.dayType.name,
                dayName = plan.focus,
                programmeWeek = plan.programmeWeek,
                capturedAt = System.currentTimeMillis()
            )
        )
        snapshotDao.upsertExercises(
            plan.exercises.mapIndexed { index, exercise ->
                val targets = exercise.snapshotTargets()
                WorkoutSnapshotExerciseEntity(
                    dateEpochDay = epochDay,
                    exerciseId = exercise.id,
                    name = exercise.name,
                    description = exercise.description,
                    sets = targets.first,
                    repetitions = targets.second,
                    durationSeconds = targets.third,
                    restSeconds = exercise.restSeconds,
                    position = index
                )
            }
        )
    }

    suspend fun captureSnapshot(date: LocalDate, today: LocalDate) {
        database.withTransaction { captureSnapshotLocked(date, today) }
    }

    /** Loads the catalogue that the resolver needs for one date. */
    suspend fun loadCatalogue(): WorkoutPlanCatalogue = buildCatalogue(
        versions = planDao.activeVersions(),
        days = planDao.days(),
        exercises = planDao.exercises(),
        progression = planDao.progression(),
        snapshots = snapshotDao.snapshots(),
        snapshotExercises = snapshotDao.snapshotExercises()
    )

    private suspend fun loadLegacySchedule(): WeeklySchedule {
        val rows = scheduleDao.getAll()
        return WeeklySchedule.fromMap(rows.associate { it.dayOfWeek to it.dayType.toDayType() })
    }

    /**
     * Moves the check-offs of a renamed exercise to its new identifier.
     *
     * The check-off of a day is stored under the identifier of the exercise, so a renamed
     * exercise would lose its history. The record moves to the new identifier and the old one is
     * removed, so a day never holds the same check-off twice.
     */
    private suspend fun migrateRenamedCompletions(
        oldDefinition: WorkoutPlanDefinition?,
        newDefinition: WorkoutPlanDefinition,
        from: LocalDate,
        to: LocalDate
    ) {
        if (oldDefinition == null) return
        if (to.isBefore(from)) return
        val rows = exerciseCompletionDao.getRange(from.toEpochDay(), to.toEpochDay())
        if (rows.isEmpty()) return
        rows.groupBy { it.dateEpochDay }.forEach { (epochDay, dayRows) ->
            val date = LocalDate.ofEpochDay(epochDay)
            val renamed = renamedExerciseIds(oldDefinition, newDefinition, date.dayOfWeek.value)
            renamed.forEach { (oldId, newId) ->
                val old = dayRows.firstOrNull { it.exerciseId == oldId } ?: return@forEach
                val existing = dayRows.firstOrNull { it.exerciseId == newId }
                if (existing == null) {
                    exerciseCompletionDao.upsert(
                        ExerciseCompletionEntity(
                            dateEpochDay = epochDay,
                            exerciseId = newId,
                            completed = old.completed,
                            updatedAt = old.updatedAt
                        )
                    )
                }
                exerciseCompletionDao.delete(epochDay, oldId)
            }
        }
    }

    private suspend fun writeVersion(
        versionId: String,
        planId: String,
        versionNumber: Int,
        definition: WorkoutPlanDefinition,
        effectiveStart: LocalDate,
        source: String
    ) {
        planDao.upsertVersion(
            WorkoutPlanVersionEntity(
                versionId = versionId,
                planId = planId,
                versionNumber = versionNumber,
                name = definition.name,
                description = definition.description,
                durationWeeks = definition.durationWeeks,
                effectiveStartEpochDay = effectiveStart.toEpochDay(),
                effectiveEndEpochDay = null,
                status = "ACTIVE",
                source = source,
                createdAt = System.currentTimeMillis()
            )
        )
        definition.days.forEach { day ->
            val dayId = UUID.randomUUID().toString()
            planDao.upsertDay(
                WorkoutPlanDayEntity(
                    dayId = dayId,
                    versionId = versionId,
                    dayOfWeek = day.dayOfWeek,
                    name = day.name,
                    type = day.type.name,
                    position = day.dayOfWeek
                )
            )
            day.exercises.forEach { exercise ->
                planDao.upsertExercise(
                    WorkoutPlanExerciseEntity(
                        dayId = dayId,
                        exerciseId = exercise.id,
                        versionId = versionId,
                        name = exercise.name,
                        description = exercise.description,
                        sets = exercise.target.sets,
                        repetitions = exercise.target.repetitions,
                        durationSeconds = exercise.target.durationSeconds,
                        restSeconds = exercise.restSeconds,
                        position = exercise.position
                    )
                )
                exercise.progression.forEach { step ->
                    planDao.upsertProgression(
                        WorkoutPlanProgressionEntity(
                            progressionId = UUID.randomUUID().toString(),
                            dayId = dayId,
                            exerciseId = exercise.id,
                            versionId = versionId,
                            fromWeek = step.fromWeek,
                            toWeek = step.toWeek,
                            sets = step.target.sets,
                            repetitions = step.target.repetitions,
                            durationSeconds = step.target.durationSeconds
                        )
                    )
                }
            }
        }
    }

    /**
     * Closes the versions that the new effective date replaces.
     *
     * Versions that start later are superseded, versions that are already running are closed the
     * day before the new version starts. The new version is never part of the calculation, so it
     * can never close or supersede itself.
     */
    private suspend fun closePreviousVersions(effectiveStart: LocalDate, newVersionId: String) {
        val versions = planDao.activeVersions()
            .filter { it.versionId != newVersionId }
            .map { it.toDomain() }
        WorkoutPlanTimeline.closures(
            versions = versions,
            effectiveStart = effectiveStart,
            newVersionId = newVersionId
        ).forEach { closure ->
            if (closure.superseded) {
                planDao.supersedeVersion(closure.versionId)
            } else if (closure.effectiveEnd != null) {
                planDao.setVersionEnd(closure.versionId, closure.effectiveEnd.toEpochDay())
            }
        }
    }

    private fun buildCatalogue(
        versions: List<WorkoutPlanVersionEntity>,
        days: List<WorkoutPlanDayEntity>,
        exercises: List<WorkoutPlanExerciseEntity>,
        progression: List<WorkoutPlanProgressionEntity>,
        snapshots: List<WorkoutSnapshotEntity>,
        snapshotExercises: List<WorkoutSnapshotExerciseEntity>
    ): WorkoutPlanCatalogue {
        val exercisesByDay = exercises.groupBy { it.dayId }
        val progressionByExercise = progression.groupBy { it.dayId to it.exerciseId }
        return WorkoutPlanCatalogue(
            versions = versions.map { it.toDomain() },
            days = days.map { day ->
                PlanDay(
                    dayId = day.dayId,
                    versionId = day.versionId,
                    dayOfWeek = day.dayOfWeek,
                    name = day.name,
                    type = day.type.toDayType(),
                    position = day.position,
                    exercises = exercisesByDay[day.dayId].orEmpty().map { exercise ->
                        PlanExercise(
                            exerciseId = exercise.exerciseId,
                            dayId = exercise.dayId,
                            versionId = exercise.versionId,
                            name = exercise.name,
                            description = exercise.description,
                            restSeconds = exercise.restSeconds,
                            target = ExerciseTarget(
                                sets = exercise.sets,
                                repetitions = exercise.repetitions,
                                durationSeconds = exercise.durationSeconds
                            ),
                            position = exercise.position,
                            progression = progressionByExercise[exercise.dayId to exercise.exerciseId]
                                .orEmpty()
                                .map { step ->
                                    ProgressionStep(
                                        fromWeek = step.fromWeek,
                                        toWeek = step.toWeek,
                                        target = ExerciseTarget(
                                            sets = step.sets,
                                            repetitions = step.repetitions,
                                            durationSeconds = step.durationSeconds
                                        )
                                    )
                                }
                        )
                    }
                )
            },
            snapshots = snapshots.associate { snapshot ->
                val date = LocalDate.ofEpochDay(snapshot.dateEpochDay)
                date to WorkoutSnapshot(
                    date = date,
                    versionId = snapshot.versionId,
                    planId = snapshot.planId,
                    dayType = snapshot.dayType.toDayType(),
                    dayName = snapshot.dayName,
                    programmeWeek = snapshot.programmeWeek,
                    exercises = snapshotExercises
                        .filter { it.dateEpochDay == snapshot.dateEpochDay }
                        .map { exercise ->
                            SnapshotExercise(
                                id = exercise.exerciseId,
                                name = exercise.name,
                                description = exercise.description,
                                sets = exercise.sets,
                                repetitions = exercise.repetitions,
                                durationSeconds = exercise.durationSeconds,
                                restSeconds = exercise.restSeconds,
                                position = exercise.position
                            )
                        }
                )
            }
        )
    }

    private fun WorkoutPlanVersionEntity.toDomain(): PlanVersion = PlanVersion(
        versionId = versionId,
        planId = planId,
        versionNumber = versionNumber,
        name = name,
        description = description,
        durationWeeks = durationWeeks,
        effectiveStart = LocalDate.ofEpochDay(effectiveStartEpochDay),
        effectiveEnd = effectiveEndEpochDay?.let { LocalDate.ofEpochDay(it) },
        source = source,
        createdAt = createdAt
    )

    private fun PendingWorkoutSubmissionEntity.toDomain(): PendingSubmission {
        val plan = payloadJson?.let { payload ->
            (WorkoutPlanJson.parse(payload) as? WorkoutPlanParseResult.Valid)?.plan
        }
        return PendingSubmission(
            submissionId = submissionId,
            planName = planName,
            description = description,
            durationWeeks = durationWeeks,
            source = WorkoutPlanSource.fromName(source),
            sourceName = sourceName,
            submittedAt = submittedAt,
            status = SubmissionStatus.fromName(status),
            validationError = validationError,
            plan = plan
        )
    }

    private fun String.toDayType(): DayType = toDayTypeOrNull() ?: DayType.EXERCISE

    private fun String.toDayTypeOrNull(): DayType? =
        runCatching { DayType.valueOf(this) }.getOrNull()
}

/**
 * The exercises of a weekday whose identifier changed.
 *
 * An exercise keeps its history when only its identifier changed, so the new identifier is
 * matched to the old one by the name of the exercise inside the same weekday.
 */
internal fun renamedExerciseIds(
    oldDefinition: WorkoutPlanDefinition,
    newDefinition: WorkoutPlanDefinition,
    dayOfWeek: Int
): Map<String, String> {
    val oldExercises = oldDefinition.dayFor(dayOfWeek)?.exercises.orEmpty()
    val newExercises = newDefinition.dayFor(dayOfWeek)?.exercises.orEmpty()
    val renamed = LinkedHashMap<String, String>()
    val used = HashSet<String>()
    newExercises.forEach { exercise ->
        val match = oldExercises.firstOrNull { candidate ->
            candidate.id != exercise.id &&
                candidate.name.equals(exercise.name, ignoreCase = true) &&
                !used.contains(candidate.id)
        } ?: return@forEach
        used.add(match.id)
        renamed[match.id] = exercise.id
    }
    return renamed
}

private fun WorkoutExercise.snapshotTargets(): Triple<Int?, Int?, Int?> =
    when (val prescription = this.prescription) {
        is ExercisePrescription.Repetitions -> Triple(prescription.sets, prescription.repetitions, null)
        is ExercisePrescription.Duration -> Triple(
            prescription.sets,
            null,
            if (prescription.duration.unit == WorkoutTimeUnit.MINUTES) {
                prescription.duration.amount * 60
            } else {
                prescription.duration.amount
            }
        )
        ExercisePrescription.Unspecified -> Triple(null, null, null)
    }

private fun <T1, T2, T3, T4, T5, T6, R> combineFlows(
    first: Flow<T1>,
    second: Flow<T2>,
    third: Flow<T3>,
    fourth: Flow<T4>,
    fifth: Flow<T5>,
    sixth: Flow<T6>,
    transform: (T1, T2, T3, T4, T5, T6) -> R
): Flow<R> = combine(first, second, third) { a, b, c -> Triple(a, b, c) }
    .combine(combine(fourth, fifth, sixth) { d, e, f -> Triple(d, e, f) }) { left, right ->
        transform(left.first, left.second, left.third, right.first, right.second, right.third)
    }

/** Builds the resolver of the app from the stored catalogue. */
fun WorkoutPlanCatalogue.resolver(
    legacySchedule: WeeklySchedule = WeeklySchedule.EMPTY,
    today: LocalDate = LocalDate.now()
): WorkoutPlanResolver = WorkoutPlanResolver(this, legacySchedule, today)
