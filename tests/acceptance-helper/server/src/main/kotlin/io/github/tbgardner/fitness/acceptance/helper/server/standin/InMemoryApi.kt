package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.backend.api.Router
import io.github.tbgardner.fitness.backend.api.apiRouter
import io.github.tbgardner.fitness.backend.deletion.AccountDeletion
import io.github.tbgardner.fitness.backend.deletion.AccountDisabler
import io.github.tbgardner.fitness.backend.deletion.DeletionStarter
import io.github.tbgardner.fitness.backend.deletion.RequestAccountDeletion
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.exercise.CreateExercise
import io.github.tbgardner.fitness.backend.exercise.CreateResult
import io.github.tbgardner.fitness.backend.exercise.ExerciseStore
import io.github.tbgardner.fitness.backend.exercise.ListExercises
import io.github.tbgardner.fitness.backend.profile.AcceptPrivacyNotice
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.backend.profile.GetProfile
import io.github.tbgardner.fitness.backend.profile.NoticeGate
import io.github.tbgardner.fitness.backend.profile.PrivacyVersionRecorder
import io.github.tbgardner.fitness.backend.profile.ProfileStore
import io.github.tbgardner.fitness.backend.rest.GetRestSettings
import io.github.tbgardner.fitness.backend.rest.KeepResult
import io.github.tbgardner.fitness.backend.rest.KeptRest
import io.github.tbgardner.fitness.backend.rest.RestSettingsReader
import io.github.tbgardner.fitness.backend.rest.RestStore
import io.github.tbgardner.fitness.backend.rest.SetRestTime
import io.github.tbgardner.fitness.backend.rest.SetRestTimer
import io.github.tbgardner.fitness.backend.workout.ChangeResult
import io.github.tbgardner.fitness.backend.workout.CreateWorkout
import io.github.tbgardner.fitness.backend.workout.DeleteWorkout
import io.github.tbgardner.fitness.backend.workout.GetPreviousPerformance
import io.github.tbgardner.fitness.backend.workout.GetWorkout
import io.github.tbgardner.fitness.backend.workout.ListPersonalRecords
import io.github.tbgardner.fitness.backend.workout.ListWorkouts
import io.github.tbgardner.fitness.backend.workout.UpdateWorkout
import io.github.tbgardner.fitness.backend.workout.VisibleExercises
import io.github.tbgardner.fitness.backend.workout.WorkoutStore
import io.github.tbgardner.fitness.shared.calculation.previousPerformance
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Profile
import io.github.tbgardner.fitness.shared.model.Workout
import kotlinx.datetime.LocalDate
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

/**
 * The API service's own router (COMP-6, DES-001 D-4) with in-memory stores in place of the DynamoDB table and the user pool
 * (PLAN-001/TASK-61). No code of COMP-6 changes: [apiRouter] takes every operation with its stores. The stores keep what the
 * Dynamo ones keep, per user, and every write checks the profile as the table's transactions do (DES-001 §9 "Deleted accounts").
 */
class InMemoryApi(private val state: StandInState) {
    private val profiles = HashMap<String, Profile>()
    private val exercises = HashMap<String, MutableList<Pair<String, Exercise>>>()
    private val workouts = HashMap<String, MutableMap<String, Workout>>()
    private val restTimers = HashMap<String, Pair<Boolean, Instant>>()
    private val restTimes = HashMap<String, MutableMap<String, Pair<Int, Instant>>>()

    private val profileStore =
        object : ProfileStore {
            override fun find(userId: String): Profile? = synchronized(this@InMemoryApi) { profiles[userId] }

            override fun create(profile: Profile): Boolean =
                synchronized(this@InMemoryApi) { profiles.putIfAbsent(profile.userId, profile) == null }

            override fun delete(userId: String) {
                synchronized(this@InMemoryApi) { profiles.remove(userId) }
            }
        }

    private val accounts =
        AccountDirectory { username ->
            state.user(username)?.let { Account(it.enabled, it.email, it.privacyVersion, it.createdAt.toKotlinInstant()) }
        }

    /** The user pool's side of `acceptPrivacyNotice` (ARCH-004 AP-2): the version goes on the account. */
    private val versionRecorder = PrivacyVersionRecorder { username, version -> state.user(username)?.privacyVersion = version }

    private val exerciseStore =
        object : ExerciseStore {
            override fun list(userId: String): List<Exercise> =
                synchronized(this@InMemoryApi) { exercises[userId].orEmpty().map { it.second } }

            override fun create(userId: String, exercise: Exercise, nameKey: String): CreateResult = synchronized(this@InMemoryApi) {
                if (userId !in profiles) return CreateResult.NO_PROFILE
                val own = exercises.getOrPut(userId) { mutableListOf() }
                if (own.any { it.first == nameKey }) return CreateResult.NAME_TAKEN
                own += nameKey to exercise
                CreateResult.CREATED
            }
        }

    /** The rest items (ARCH-006 §5.2): a change is kept unless the one kept is newer (AP-2), after the profile check. */
    private val restStore =
        object : RestStore {
            override fun read(userId: String): KeptRest = synchronized(this@InMemoryApi) {
                KeptRest(restTimers[userId]?.first ?: false, restTimes[userId].orEmpty().mapValues { it.value.first })
            }

            override fun keepTimer(userId: String, on: Boolean, changedAt: Instant): KeepResult = synchronized(this@InMemoryApi) {
                if (userId !in profiles) return KeepResult.NO_PROFILE
                if (restTimers[userId]?.second?.let { it > changedAt } == true) return KeepResult.NEWER_KEPT
                restTimers[userId] = on to changedAt
                KeepResult.KEPT
            }

            override fun keepTime(userId: String, exerciseId: String, seconds: Int, changedAt: Instant): KeepResult =
                synchronized(this@InMemoryApi) {
                    if (userId !in profiles) return KeepResult.NO_PROFILE
                    val own = restTimes.getOrPut(userId) { mutableMapOf() }
                    if (own[exerciseId]?.second?.let { it > changedAt } == true) return KeepResult.NEWER_KEPT
                    own[exerciseId] = seconds to changedAt
                    KeepResult.KEPT
                }
        }

    private val workoutStore =
        object : WorkoutStore {
            private fun own(userId: String) = workouts.getOrPut(userId) { mutableMapOf() }

            override fun find(userId: String, workoutId: String): Workout? = synchronized(this@InMemoryApi) { own(userId)[workoutId] }

            override fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate): List<Workout> =
                synchronized(this@InMemoryApi) { own(userId).values.filter { it.localDate in from..to } }

            override fun create(userId: String, workout: Workout): Boolean = synchronized(this@InMemoryApi) {
                if (userId !in profiles) return false
                own(userId)[workout.id] = workout
                true
            }

            override fun update(userId: String, previous: Workout, updated: Workout): ChangeResult = synchronized(this@InMemoryApi) {
                if (userId !in profiles) return ChangeResult.NO_PROFILE
                if (own(userId)[previous.id]?.updatedAt != previous.updatedAt) return ChangeResult.CHANGED
                own(userId)[updated.id] = updated
                ChangeResult.DONE
            }

            override fun delete(userId: String, previous: Workout): ChangeResult = synchronized(this@InMemoryApi) {
                if (own(userId)[previous.id]?.updatedAt != previous.updatedAt) return ChangeResult.CHANGED
                own(userId).remove(previous.id)
                ChangeResult.DONE
            }

            override fun previousPerformance(userId: String, exerciseId: String, before: PerformedAt, excludeWorkoutId: String?) =
                previousPerformance(performanceItems(userId), exerciseId, before, excludeWorkoutId)

            override fun performanceItems(userId: String): List<PerformanceItem> = synchronized(this@InMemoryApi) {
                own(userId).values.flatMap { w -> w.exercises.map { PerformanceItem(it.exerciseId, w.id, w.performedAt, it.sets) } }
            }
        }

    /** Account deletion (DES-001 AP-8) done at once: the account is disabled, then its data and the account itself go. */
    private val disabler = AccountDisabler { username -> state.user(username)?.enabled = false }
    private val starter =
        DeletionStarter { deletion: AccountDeletion ->
            removeData(deletion.userId)
            state.remove(deletion.username)
        }

    init {
        // An admin delete (the helper's deleteUser) also ends the account's data, as account deletion does.
        state.onUserRemoved { removeData(it.userId) }
    }

    /** FLC-046: the stand-in's resetUserData: the user's custom exercises and workouts go, the profile stays. */
    fun resetData(userId: String): Int = synchronized(this) {
        val removed = (exercises.remove(userId)?.size ?: 0) + (workouts.remove(userId)?.size ?: 0) +
            (if (restTimers.remove(userId) != null) 1 else 0) + (restTimes.remove(userId)?.size ?: 0)
        removed
    }

    /** FLC-077: the stand-in's resetProviderNotice: the accepted version and the profile go, the user stays. 0 when there is no user. */
    fun resetProviderNotice(username: String): Int {
        val user = state.user(username) ?: return 0
        val version = state.removePrivacyVersion(username)
        val profile = synchronized(this) { profiles.remove(user.userId) != null }
        return listOf(version, profile).count { it }
    }

    private fun removeData(userId: String) = synchronized(this) {
        profiles.remove(userId)
        exercises.remove(userId)
        workouts.remove(userId)
        restTimers.remove(userId)
        restTimes.remove(userId)
    }

    val router: Router =
        run {
            val catalogue = Catalogue.bundled()
            val ensureProfile = EnsureProfile(profileStore, accounts)
            val visible = VisibleExercises(catalogue, exerciseStore)
            val restSettings = RestSettingsReader(catalogue, restStore)
            apiRouter(
                GetProfile(ensureProfile),
                ListExercises(catalogue, exerciseStore),
                CreateExercise(catalogue, exerciseStore, ensureProfile),
                RequestAccountDeletion(accounts, disabler, starter),
                CreateWorkout(visible, workoutStore, ensureProfile),
                GetWorkout(visible, workoutStore),
                UpdateWorkout(visible, workoutStore, ensureProfile),
                DeleteWorkout(workoutStore),
                GetPreviousPerformance(visible, workoutStore),
                ListWorkouts(visible, workoutStore),
                ListPersonalRecords(visible, workoutStore),
                GetRestSettings(restSettings),
                SetRestTimer(restSettings, restStore, ensureProfile),
                SetRestTime(restSettings, restStore, visible, ensureProfile),
                AcceptPrivacyNotice(profileStore, accounts, versionRecorder, ensureProfile),
                NoticeGate(profileStore, accounts),
            )
        }
}
