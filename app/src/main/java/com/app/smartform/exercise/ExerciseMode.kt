package com.app.smartform.exercise

import com.app.smartform.guide.Guide
import com.app.smartform.guide.GuideMotion
import com.app.smartform.pose.BodyPart
import com.app.smartform.pose.FormRule
import com.app.smartform.reps.RepThresholds
import com.app.smartform.reps.StrayCheck

/**
 * Everything the app knows about each exercise, in the order they are offered. To add one, add
 * it here and put the pictures for its guide into assets/guide, in a folder named like its
 * [key]. No other code names an exercise.
 *
 * Every exercise starts with straight arms or legs, bends them, and straightens them again.
 */
enum class ExerciseMode(
    /** Names its saved range and its guide. People have both on their phones, so don't change it. */
    val key: String,
    val title: String,

    /** What bends: the arms at the elbows, or the legs at the knees. */
    val workingPart: BodyPart,
    /** True if each arm or leg does reps of its own. Otherwise both sides are averaged. */
    val eachSideCounts: Boolean = false,
    /** True if bending lifts the weight, so the depth bar fills from the bottom. */
    val bendsUpwards: Boolean = false,

    /** The joint's angle at both ends of a rep, until someone calibrates their own. */
    val defaultRange: RepThresholds,
    /**
     * The shortest controlled rep. This only covers bending past a quarter of the target depth
     * and back (see RepCounter), about two thirds of what a stopwatch would show.
     */
    val minTempoMs: Long,
    val formRules: List<FormRule>,
    val strayCheck: StrayCheck,
    val words: ExerciseWords,

    guideTips: List<String>,
    guidePicture: String,
    guideMotion: GuideMotion
) {
    CURL(
        key = "curl",
        title = "Curl",
        workingPart = BodyPart.ARMS,
        eachSideCounts = true,
        bendsUpwards = true,
        defaultRange = RepThresholds(straight = 150.0, bent = 70.0),
        minTempoMs = 700,
        formRules = listOf(FormRule.ELBOWS_IN_VIEW, FormRule.BACK_UPRIGHT),
        strayCheck = StrayCheck.STANDS_STILL_FIRST,
        words = ExerciseWords(
            deeper = "Curl higher",
            howToGoDeeper = "Curl up",
            fullDepth = "Full curl",
            straightPose = "Let your arms hang straight",
            bentPose = "Curl all the way up and hold",
            notStraight = "Straighten your arms"
        ),
        guideTips = listOf("Keep your elbows by your sides", "Curl all the way up", "Lower slowly to straight arms"),
        guidePicture = "A person curling two dumbbells",
        guideMotion = GuideMotion(frames = 32, outMs = 900, holdMs = 250, backMs = 1300, restMs = 350)
    ),
    SQUAT(
        key = "squat",
        title = "Squat",
        workingPart = BodyPart.LEGS,
        defaultRange = RepThresholds(straight = 165.0, bent = 115.0),
        minTempoMs = 1_100,
        // Nothing about the knees or the back: both bend in every good squat.
        formRules = listOf(FormRule.KNEES_IN_VIEW),
        strayCheck = StrayCheck.HIPS_GO_DOWN,
        words = ExerciseWords(
            deeper = "Go lower",
            howToGoDeeper = "Sit lower",
            fullDepth = "Full depth",
            straightPose = "Stand up straight",
            bentPose = "Squat to your lowest point and hold",
            notStraight = "Straighten your legs"
        ),
        guideTips = listOf("Feet shoulder-width apart", "Sit back until your thighs are level", "Stand tall to finish the rep"),
        guidePicture = "A person doing a squat",
        guideMotion = GuideMotion(frames = 32, outMs = 1070, holdMs = 250, backMs = 800, restMs = 450)
    ),
    PUSHUP(
        key = "pushup",
        title = "Push-up",
        workingPart = BodyPart.ARMS,
        defaultRange = RepThresholds(straight = 165.0, bent = 100.0),
        minTempoMs = 900,
        formRules = listOf(FormRule.PUSHUP_POSITION),
        strayCheck = StrayCheck.NOT_NEEDED,
        words = ExerciseWords(
            deeper = "Go lower",
            howToGoDeeper = "Lower your chest",
            fullDepth = "Full depth",
            straightPose = "Hold the top of a push-up",
            bentPose = "Lower to the bottom and hold",
            notStraight = "Straighten your arms",
            startNote = "Place your phone beside you, so it sees you side-on."
        ),
        guideTips = listOf("Turn side-on to your phone", "Keep one line from head to heels", "Lower your chest, then press up"),
        guidePicture = "A person doing a push-up",
        guideMotion = GuideMotion(frames = 32, outMs = 1000, holdMs = 150, backMs = 750, restMs = 400)
    );

    val guide = Guide(key, title, guideTips, guidePicture, guideMotion)
}

/** What the app says about an exercise. */
class ExerciseWords(
    /** Two words after a rep that stopped short, as in "Go lower". */
    val deeper: String,
    /** The same in a sentence that goes on: "Sit lower until the bar is full." */
    val howToGoDeeper: String,
    val fullDepth: String,
    /** How to get into both ends of a rep while calibrating, and what to say if the first isn't straight. */
    val straightPose: String,
    val bentPose: String,
    val notStraight: String,
    /** Something to know before starting, if there is anything. */
    val startNote: String? = null
)
