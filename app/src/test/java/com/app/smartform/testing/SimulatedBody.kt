package com.app.smartform.testing

import android.graphics.Rect
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PosePoint
import com.google.mlkit.vision.pose.PoseLandmark
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val WIDTH = 480
private const val HEIGHT = 640
private const val FLOOR_Y = 520f

private fun poseFrame(points: Map<Int, PosePoint>) =
    PoseFrame(WIDTH, HEIGHT, Rect(0, 0, WIDTH, HEIGHT), 0, true, points)

// ---- Flat figure: exact joint angles, always level and facing the camera ---------------

/**
 * A level, front-facing figure with exactly the given joint angles. Use it when the test is
 * about counting, scoring, or timing and the camera view shouldn't matter.
 *
 * @param shoulderDropPx lowers the left shoulder, to fake a bad-posture frame.
 */
fun flatFigure(
    knee: Double = 175.0,
    leftElbow: Double = 170.0,
    rightElbow: Double = 170.0,
    rightKnee: Double = knee,
    shoulderDropPx: Float = 0f
): PoseFrame {
    val points = HashMap<Int, PosePoint>()
    fun put(type: Int, x: Double, y: Double) {
        points[type] = PosePoint(x.toFloat(), y.toFloat(), 0.95f)
    }

    fun limb(top: Int, joint: Int, end: Int, x: Double, y: Double, length: Double, angle: Double, side: Int) {
        val a = Math.toRadians(angle)
        put(top, x, y)
        put(joint, x, y + length)
        put(end, x + side * length * sin(a), y + length - length * cos(a))
    }

    val drop = shoulderDropPx.toDouble()
    limb(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST, 300.0, 200.0 + drop, 60.0, leftElbow, 1)
    limb(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST, 180.0, 200.0, 60.0, rightElbow, -1)
    limb(PoseLandmark.LEFT_HIP, PoseLandmark.LEFT_KNEE, PoseLandmark.LEFT_ANKLE, 280.0, 340.0, 90.0, knee, 1)
    limb(PoseLandmark.RIGHT_HIP, PoseLandmark.RIGHT_KNEE, PoseLandmark.RIGHT_ANKLE, 200.0, 340.0, 90.0, rightKnee, -1)

    // The lower foot stays on the floor, so bending the knees lowers the body.
    val foot = maxOf(points.getValue(PoseLandmark.LEFT_ANKLE).y, points.getValue(PoseLandmark.RIGHT_ANKLE).y)
    return poseFrame(points.mapValues { (_, p) -> p.copy(y = p.y + FLOOR_Y - foot) })
}

// ---- 3D body: seen through a camera that can move and tilt ------------------------------

/** Metres. x = the person's left, y = up, z = the way they face. */
data class Vec(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec(x * k, y * k, z * k)
    fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    fun length() = sqrt(dot(this))
    fun unit() = this * (1 / length())
}

/** Places the middle joint of a two-bone limb, bending toward [bend]. */
private fun middleJoint(from: Vec, to: Vec, upper: Double, lower: Double, bend: Vec): Vec {
    val reach = min((to - from).length(), upper + lower - 1e-6)
    val along = (to - from).unit()
    val p = (upper * upper - lower * lower + reach * reach) / (2 * reach)
    val out = sqrt(max(0.0, upper * upper - p * p))
    val dir = (bend - along * bend.dot(along)).unit()
    return from + along * p + dir * out
}

/** @param depth 0 = standing with nearly straight knees (about 174 degrees), 1 = below parallel. */
fun squatBody(depth: Double): Map<Int, Vec> {
    val joints = HashMap<Int, Vec>()
    val hipY = 0.935 - 0.475 * depth
    val hipZ = -0.28 * depth
    val lean = Math.toRadians(5 + 38 * depth)
    val toeOut = Math.toRadians(25.0)
    for ((side, offset) in listOf(1.0 to 0, -1.0 to 1)) {
        val ankle = Vec(side * 0.18, 0.08, 0.0)
        val hip = Vec(side * 0.10, hipY, hipZ)
        val shoulder = Vec(side * 0.18, hipY + 0.5 * cos(lean), hipZ + 0.5 * sin(lean))
        joints[PoseLandmark.LEFT_HIP + offset] = hip
        joints[PoseLandmark.LEFT_ANKLE + offset] = ankle
        joints[PoseLandmark.LEFT_KNEE + offset] =
            middleJoint(hip, ankle, 0.43, 0.43, Vec(side * sin(toeOut), 0.0, cos(toeOut)))
        joints[PoseLandmark.LEFT_SHOULDER + offset] = shoulder
        joints[PoseLandmark.LEFT_ELBOW + offset] = shoulder + Vec(0.0, -0.05, 0.28)
        joints[PoseLandmark.LEFT_WRIST + offset] = shoulder + Vec(0.0, 0.0, 0.52)
    }
    return joints
}

/**
 * Someone walking the way they face, two steps per second, [distanceM] from where [squatBody] stands.
 */
fun walkingBody(time: Double, distanceM: Double): Map<Int, Vec> {
    val joints = HashMap(squatBody(0.0))
    for ((side, offset) in listOf(1.0 to 0, -1.0 to 1)) {
        val phase = 2 * PI * time + if (offset == 0) 0.0 else PI
        val hip = joints.getValue(PoseLandmark.LEFT_HIP + offset)
        val ankle = Vec(side * 0.10, 0.08 + 0.22 * max(0.0, sin(phase)), -0.25 * cos(phase))
        joints[PoseLandmark.LEFT_ANKLE + offset] = ankle
        joints[PoseLandmark.LEFT_KNEE + offset] = middleJoint(hip, ankle, 0.43, 0.43, Vec(0.0, 0.0, 1.0))

        // Arms hang down and swing against the legs, bending a little on the way forward.
        val shoulder = joints.getValue(PoseLandmark.LEFT_SHOULDER + offset)
        val swing = 0.35 * cos(phase)
        val elbow = shoulder + Vec(side * 0.04, -0.29 * cos(swing), 0.29 * sin(swing))
        val forearm = swing + 0.25 + 0.25 * max(0.0, cos(phase))
        joints[PoseLandmark.LEFT_ELBOW + offset] = elbow
        joints[PoseLandmark.LEFT_WRIST + offset] = elbow + Vec(side * 0.02, -0.26 * cos(forearm), 0.26 * sin(forearm))
    }
    return joints.mapValues { it.value + Vec(0.0, 0.0, distanceM) }
}

/** @param depth 0 = arms nearly locked out (about 172 degrees), 1 = chest near the floor. */
fun pushupBody(depth: Double): Map<Int, Vec> {
    val joints = HashMap<Int, Vec>()
    val shoulderY = 0.615 - 0.395 * depth
    val slope = (shoulderY - 0.08) / 1.35
    for ((side, offset) in listOf(1.0 to 0, -1.0 to 1)) {
        val shoulder = Vec(side * 0.18, shoulderY, 0.65)
        val hip = Vec(side * 0.10, shoulderY - slope * 0.5, 0.15)
        val ankle = Vec(side * 0.08, 0.08, -0.70)
        val wrist = Vec(side * 0.24, 0.05, 0.65)
        joints[PoseLandmark.LEFT_SHOULDER + offset] = shoulder
        joints[PoseLandmark.LEFT_HIP + offset] = hip
        joints[PoseLandmark.LEFT_KNEE + offset] = (hip + ankle) * 0.5
        joints[PoseLandmark.LEFT_ANKLE + offset] = ankle
        joints[PoseLandmark.LEFT_WRIST + offset] = wrist
        joints[PoseLandmark.LEFT_ELBOW + offset] =
            middleJoint(shoulder, wrist, 0.30, 0.27, Vec(side * 0.7, 0.0, -0.7))
    }
    return joints
}

/** The same body with some joints shifted by [by] metres. */
fun Map<Int, Vec>.shift(by: Vec, vararg joints: Int): Map<Int, Vec> =
    mapValues { (type, v) -> if (type in joints) v + by else v }

/**
 * A phone camera looking at the body.
 *
 * @param yawDeg   0 = facing the person, 90 = from their side.
 * @param rollDeg  how far the phone leans to one side.
 * @param noisePx  landmark jitter. Seeded, so every run is identical.
 */
class SimCamera(
    yawDeg: Double = 0.0,
    rollDeg: Double = 0.0,
    private val heightM: Double = 0.9,
    private val distanceM: Double = 2.4,
    private val noisePx: Double = 0.0,
    seed: Long = 7
) {
    private val yaw = Math.toRadians(yawDeg)
    private val roll = Math.toRadians(rollDeg)
    private val random = Random(seed)
    private val focalPx = 457.0

    fun view(joints: Map<Int, Vec>): PoseFrame = poseFrame(joints.mapValues { project(it.value) })

    private fun project(v: Vec): PosePoint {
        val x = v.x * cos(yaw) - v.z * sin(yaw)
        val z = v.x * sin(yaw) + v.z * cos(yaw)
        val u = focalPx * x / (distanceM - z)
        val w = -focalPx * (v.y - heightM) / (distanceM - z)
        return PosePoint(
            (WIDTH / 2 + u * cos(roll) - w * sin(roll) + random.nextGaussian() * noisePx).toFloat(),
            (HEIGHT / 2 + u * sin(roll) + w * cos(roll) + random.nextGaussian() * noisePx).toFloat(),
            0.95f
        )
    }
}
