package com.emilioeh.tomo.ui.being

import com.emilioeh.tomo.ui.theme.Side
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** What Tomo does by itself when nothing happens. */
enum class Idle { LAVA, CATCH, SEE_SAW, PEEK }

/** A small rounded triangle that floats around the two forms. */
class Spark(val homeX: Float, val homeY: Float, val homeTurn: Float, val phase: Float, val r: Float) {
    var x = homeX
    var y = homeY
    var turn = homeTurn
    var vx = 0f
    var vy = 0f
    var turning = 0f
    var sx = 0f
    var sy = 0f

    /** The dance on top: it floats along behind the two, and tips over a little on the way. */
    val swung = Swung()
    var tip = 0f

    fun rest(away: Float) {
        swung.rest()
        tip = 0f
        x = homeX + away
        y = homeY
        turn = homeTurn
        vx = 0f
        vy = 0f
        turning = 0f
        sx = 0f
        sy = 0f
    }
}

/** A speck of the tiny puff when the two meet. */
class Speck(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, val lives: Float, val color: Int) {
    var age = 0f
}

/**
 * Tomo, from Emilio's own brief: two forms that melt, meet and part, the bright lens they share, and two small rounded
 * triangles. No face. Moves never cut, they blend, and each one pulls back a little first. It knows nothing about the
 * app: whoever owns it says what just happened. Main thread only.
 */
class Being(phase: Float = 0f, private val chance: Random = Random.Default) {
    val left = Cluster(Side.LEFT)
    val right = Cluster(Side.RIGHT)
    val sparks = listOf(Spark(29f, 97f, -20f, .3f, 13.2f), Spark(227f, 157f, 22f, 2.8f, 13.4f))
    val specks = ArrayList<Speck>()
    val hues = Hues(phase * 31)

    /** No FM-1: the two stay apart, and look at each other. */
    var parted = false

    /** Somebody records: the left one stands tall, the right one lies low and listens. */
    var listening = false


    /** After a spin the two have changed places, and each keeps its color. */
    var swapped = false
        private set
    var flash = 0f
        private set

    // ---- what the music does with it, from 0 to 1. Whoever listens says it, see [Dance].

    /** Its steady swing with the beat. All below only says how big and how deep that is. */
    val sway = Sway()

    /** Low and long: it sinks deeper into every step. */
    var bass = 0f

    /** Drums: a small nod on the beat. */
    var drums = 0f

    /** Chords bring the two closer, and the lens they share lights up. Without an FM-1 that is when they meet. */
    var chords = 0f

    /** A tune lets it lean, slowly, to one side and then to the other. */
    var tune = 0f

    /** How much music there is at all. */
    var loud = 0f

    /** How bright the lens is. */
    val glow get() = max(flash, chords * .5f)

    private var dancing = 1f

    /** The bit of wax that flies from one to the other. */
    val bubble = Ball(0f, 0f, 13f, Role.UPPER, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    var flying = false
        private set

    /** From 0 to 1 along its way. */
    var flown = 0f
        private set
    var bubbleGoesLeft = false
        private set

    var idle = Idle.LAVA
        private set

    private var t = phase * 7
    private val weights = FloatArray(Idle.entries.size).also { it[0] = 1f }

    /** How much apart, from 0 to 1. */
    var apart = 0f
        private set

    private enum class Act { NONE, CLAP, SPIN, SNAP, UNFOLD }
    private var act = Act.NONE
    private var actTime = 0f
    private var hit = 0
    private var idleFor = 16f
    private var idleTurn = -1
    private var swirl = 0f
    private var role = 0f
    private var roleSpeed = 0f
    private var roleTo = 0f
    private var peekTime = 0f
    private var catchIn = 1f
    private var catchLeft = false
    private var winding = -1f
    private var lift = -1f
    private var liftMuch = 1f
    private var liftRight = false
    private var highRight = false

    // ---- his moves

    /** One goes up while the other goes down, and the triangles hop. */
    fun bounce(much: Float = 1f) {
        highRight = !highRight
        liftRight = highRight
        liftMuch = much
        lift = 0f
    }

    /** High-Five. Apart they cannot touch, so then it is a bounce. */
    fun clap() = if (parted) bounce(1f) else begin(Act.CLAP)

    /** Taffy Spin-Swap: half way round after [SPIN_HALF_SECONDS]. */
    fun spin() = begin(Act.SPIN)

    /** The FM-1 is plugged in. */
    fun snap() {
        parted = false
        begin(Act.SNAP)
    }

    /** A toss from the left one, which is him, to the right one. */
    fun catchTake() {
        if (parted) return bounce(.7f)
        toss(goesLeft = false)
    }

    /** Shake and Swirl. */
    fun shake() {
        val way = if (chance.nextBoolean()) 1f else -1f
        swirl += way * 6.8f
        each { b, _ ->
            val x = b.x - 128
            val y = b.y - 128
            val far = hypot(x, y).coerceAtLeast(1f)
            b.vx += x / far * 125
            b.vy += y / far * 125
        }
        sparks.forEachIndexed { i, s ->
            s.vx += (if (i == 1) 115 else -115) + way * 70
            s.vy += if (i == 1) -135 else 135
            s.turning += way * 290
        }
        flash = max(flash, .5f)
    }

    /** Two small round drops swell into the two forms. */
    fun unfold() {
        begin(Act.UNFOLD)
        swirl = 1.5f
        each { b, z ->
            b.x = 128 + z * 46 + (b.homeX - if (z < 0) 104 else 152) * .3f
            b.y = 128 + (b.homeY - 128) * .22f
            b.vx = z * 30
            b.vy = (b.homeY - 128) * 1.1f
            b.r = b.homeR * .42f
        }
        sparks.forEachIndexed { i, s ->
            s.x = if (i == 1) 232f else 24f
            s.y = if (i == 1) 208f else 48f
            s.vx = if (i == 1) -30f else 30f
            s.vy = if (i == 1) -45f else 45f
        }
    }

    /** A finger goes through it like through a snow globe: at ([x], [y]), and it moved by ([dx], [dy]). */
    fun stir(x: Float, y: Float, dx: Float, dy: Float) {
        swirl = (swirl + (((x - 128) * dy - (y - 128) * dx) * .0011f).coerceIn(-.9f, .9f)).coerceIn(-8.5f, 8.5f)
        fun near(px: Float, py: Float) = max(0f, 1 - hypot(px - x, py - y) / 145)
        each { b, _ ->
            val q = near(b.x, b.y) * 7.5f
            b.vx += dx * q
            b.vy += dy * q
        }
        for (s in sparks) {
            val q = near(s.x, s.y) * 10.5f
            s.vx += dx * q
            s.vy += dy * q
        }
    }

    private fun begin(what: Act) {
        act = what
        actTime = 0f
        hit = 0
    }

    private fun toss(goesLeft: Boolean) {
        if (flying || winding >= 0) return
        bubbleGoesLeft = goesLeft
        winding = 0f
    }

    private inline fun each(change: (Ball, Float) -> Unit) {
        for (b in left.balls) change(b, -1f)
        for (b in right.balls) change(b, 1f)
    }

    private fun puff(many: Int) = repeat(many) { i ->
        val a = i * TAU / many + (chance.nextFloat() - .5f) * .25f
        val v = 135 + chance.nextFloat() * 85
        specks += Speck(128 + cos(a) * 14, 128 + sin(a) * 14, cos(a) * v, sin(a) * v, 3.2f + chance.nextFloat() * 2.8f, .72f + chance.nextFloat() * .25f, i % 3)
    }

    // ---- time

    /** Goes on by [seconds], in steps small enough for the springs. [beat] is the song's beat at [bpm], or below zero while none plays. */
    fun advance(seconds: Float, beat: Double = -1.0, bpm: Double = 96.0) {
        val whole = seconds.coerceIn(0f, .1f)
        if (whole == 0f) return
        hues.drift(whole)
        val steps = max(1, kotlin.math.ceil(whole / .017f).toInt())
        val energy = loud * (.52f + .22f * drums + .2f * bass + .06f * max(chords, tune))
        repeat(steps) { i ->
            sway.go(whole / steps, if (beat < 0) beat else (beat - (steps - 1 - i) * whole / steps * bpm / 60).coerceAtLeast(0.0), bpm, energy)
            step(whole / steps, beat >= 0)
        }
    }

    private fun step(dt: Float, playing: Boolean) {
        t += dt
        // A spin swaps head and foot, so for that moment it only spins.
        dancing += ((if (act == Act.SPIN) 0f else 1f) - dancing) * (1 - exp(-dt * if (act == Act.SPIN) 7f else 3f))
        val danced = sway.much * dancing
        swirl *= exp(-dt * 1.55f)
        flash *= exp(-dt * 2.8f)
        val mode = chooseMode(dt, playing)
        val soon = 1 - exp(-dt * 3)
        for (one in Idle.entries) weights[one.ordinal] += ((if (one == mode) 1f else 0f) - weights[one.ordinal]) * soon
        // Music brings the two closer, and chords bring them together.
        val wanted = if (parted) (1 - danced * .45f - chords * .9f).coerceIn(0f, 1f) else 0f
        apart += (wanted - apart) * (1 - exp(-dt * (2 + 3 * danced)))
        peekTime += dt
        if (listening) {
            roleTo = .2f
        } else if (mode == Idle.PEEK && peekTime > 3.6f) {
            peekTime = 0f
            roleTo = 1 - roleTo
        }
        roleSpeed += ((roleTo - role) * 11 - roleSpeed * 6) * dt
        role += roleSpeed * dt

        var turn = 0f
        var long = 1f
        var together = 0f
        var quick = 1f
        val a = actTime + dt
        if (act != Act.NONE) actTime = a
        when (act) {
            Act.NONE -> Unit
            Act.CLAP -> {
                if (a < .28f) { together = smooth(a / .28f) * 44; quick = 2.4f } else if (a < .42f) { together = -30f; quick = 3.4f }
                if (hit == 0 && a > .36f) { hit = 1; flash = 1f; puff(10) }
                if (a > .72f) act = Act.NONE
            }
            Act.SNAP -> {
                if (a < .2f) {
                    together = smooth(a / .2f) * 12
                } else if (hit == 0) {
                    hit = 1
                    each { b, z -> b.vx -= 195 * z }
                    sparks.forEachIndexed { i, s ->
                        val z = if (i == 1) -1 else 1
                        s.vx += 95 * z
                        s.vy += 70 * z
                        s.turning += 180 * z
                    }
                    swirl += 1.3f
                }
                if (hit == 1 && a > .38f) { hit = 2; flash = 1f; puff(8) }
                if (a > .8f) act = Act.NONE
            }
            Act.SPIN -> if (a < WIND_UP) {
                turn = -smooth(a / WIND_UP) * .16f
            } else {
                val p = min(1f, (a - WIND_UP) / (SPIN_SECONDS - WIND_UP))
                turn = -.16f + inOut(p) * (PI.toFloat() + .16f)
                long = 1 + sin(p * PI.toFloat()) * .28f
                if (p >= 1) {
                    act = Act.NONE
                    turn = 0f
                    long = 1f
                    trade()
                }
            }
            Act.UNFOLD -> {
                if (a < .85f) quick = .65f
                if (hit == 0 && a > 1.02f) { hit = 1; flash = .8f }
                if (a > 1.5f) act = Act.NONE
            }
        }
        liftOff(dt)
        val (windLeft, windRight) = throwBubble(dt, mode)

        val lava = weights[0]
        val catching = weights[1]
        val rocking = weights[2]
        val peeking = weights[3]
        val lively = max(.32f, lava + catching * .65f + rocking * .38f + peeking * .42f) * (1 + apart * .25f) * (1 - .4f * danced)
        for (form in 0..1) {
            val isRight = form == 1
            val z = if (isRight) 1f else -1f
            val tall = if (isRight) role else 1 - role
            val wind = if (isRight) windRight else windLeft
            for (b in (if (isRight) right else left).balls) {
                val broad = b.role == Role.UPPER || b.role == Role.CENTER
                val rock = rocking * (1 - danced) * (1 - danced) * (if (playing) 0f else 1f) * sin(t * 1.25f - b.role.late) * .2f + apart * sin(t * 1.05f) * .2f * -z + turn
                val c = cos(rock)
                val s = sin(rock)
                // Apart, each one now and then leans over to look for the other, and never quite touches it.
                val reach = apart * max(0f, sin(t * .52f + if (isRight) 2.6f else 0f)).pow(3) * 9 * if (broad) 1.25f else .7f
                var tx = b.homeX + z * (apart * 57 - reach + together + wind * 12)
                var ty = b.homeY + wind * 8 + if (flying) sin(min(1f, flown) * PI.toFloat()) * (if (b.role == Role.TOP) 26 else 9) else 0f
                if (b.role == Role.RUNNER) {
                    val rise = sin(t * b.paceY + b.phase + if (isRight) 1.8f else 0f)
                    tx += (cos(t * b.paceX + b.phase * 1.3f) * b.farX + (if (isRight) -rise else rise) * 7) * lively
                    ty += rise * b.farY * lively
                    b.r += (b.homeR * (.94f + cos(t * b.paceY * 2 + b.phase) * .2f) - b.r) * min(1f, dt * 4.2f)
                } else {
                    tx += sin(t * b.paceX + b.phase) * b.farX * lively
                    ty += cos(t * b.paceY + b.phase * .8f) * b.farY * lively
                    val size = if (act == Act.UNFOLD && a < .45f) .62f else .98f + sin(t * .82f + b.phase) * .055f
                    b.r += (b.homeR * size * (if (broad) 1.07f else 1f) - b.r) * min(1f, dt * 4.6f)
                }
                val low = peeking
                if (low > .004f) {
                    val up = tall
                    val lx = Cluster.lowX(b)
                    val ly = Cluster.lowY(b)
                    tx += (lx + (Cluster.tallX(b, t) - lx) * up - b.homeX) * low
                    ty += (ly + (Cluster.tallY(b) - ly) * up - b.homeY) * low
                }
                val rx = (tx - 128) * long
                val ry = (ty - 128) / (1 + (long - 1) * .45f)
                val spinning = act == Act.SPIN
                b.pull(dt, 128 + rx * c - ry * s, 128 + rx * s + ry * c, b.stiff * quick * (if (spinning) 3f else 1f), b.damp * if (spinning) 1.7f else 1f, swirl * 1.35f)
                keepIn(b)
                dance(b, z, dt)
            }
        }
        moveSparks(dt)
        var i = specks.size
        while (--i >= 0) {
            val p = specks[i]
            p.age += dt
            p.vx *= exp(-dt * 2.8f)
            p.vy *= exp(-dt * 2.8f)
            p.x += p.vx * dt
            p.y += p.vy * dt
            if (p.age >= p.lives) specks.removeAt(i)
        }
    }

    /**
     * Where the sway takes this ball, on top of its quiet life. It leans over from its feet. They lead and the head follows a
     * little later, the right one a little after the left one, and whoever stands on the side it leans to carries the weight.
     */
    private fun dance(b: Ball, z: Float, dt: Float) {
        val much = sway.much * dancing
        val high = ((FLOOR - b.homeY) / 144).coerceIn(0f, 1f)
        val late = .19f * high + if (z > 0) .06f else 0f
        val side = sway.side(late) * much
        val down = sway.weight(.07f * high) - .5f // the weight lands with the beat
        val lean = side * (.18f + .05f * bass) + .06f * tune * much * sway.drift()
        val x = side * 3 + (FLOOR - b.homeY) * lean - z * 7 * chords
        val y = (b.homeX - 128) * lean + abs(FLOOR - b.homeY) * lean * lean / 2 + much * down * ((2 + 8 * bass) * (.4f + .6f * high) + 7 * drums * high * high) - 3 * chords
        b.swung.to(dt, x, y)
        // Where head and foot go apart the middle fills up, so that nothing pinches the waist.
        val form = (if (z < 0) left else right).balls
        val waist = if (b.role == Role.UPPER || b.role == Role.CENTER) min(.12f, abs(form[0].swung.x - form[3].swung.x) * .004f) else 0f
        val swell = .045f * bass * (1 + down) * much + .03f * chords + waist
        b.swell += (swell - b.swell) * min(1f, dt * 10)
    }

    /** Mostly the lava lamp, now and then another one, and never while music plays. */
    private fun chooseMode(dt: Float, playing: Boolean): Idle {
        if (listening) return Idle.PEEK
        if (playing) return Idle.SEE_SAW
        idleFor -= dt
        if (idleFor <= 0) {
            if (idle == Idle.LAVA) {
                val others = if (parted) listOf(Idle.SEE_SAW, Idle.PEEK) else listOf(Idle.CATCH, Idle.SEE_SAW, Idle.PEEK)
                idleTurn++
                idle = others[idleTurn % others.size]
                idleFor = 11f
            } else {
                idle = Idle.LAVA
                idleFor = 15f
            }
        }
        return idle
    }

    private fun liftOff(dt: Float) {
        if (lift < 0) return
        lift += dt
        val up = if (liftRight) 1f else -1f
        if (lift < .09f) {
            each { b, z -> b.vy += (if (z == up) -1 else 1) * 420 * liftMuch * dt }
            return
        }
        lift = -1f
        each { b, z ->
            if (z == up) {
                b.vy += 235 * liftMuch
                b.vx += 35 * up * liftMuch
            } else {
                b.vy -= 250 * liftMuch
                b.vx -= 45 * up * liftMuch
            }
        }
        sparks.forEachIndexed { i, s ->
            s.vy -= (if (i == 1) 275 else 255) * liftMuch
            s.vx += (if (i == 1) 60 else -60) * liftMuch
            s.turning += (if (i == 1) 340 else -340) * liftMuch
        }
        flash = max(flash, .7f * liftMuch)
    }

    /** Gives how far the left and the right one lean back to throw. */
    private fun throwBubble(dt: Float, mode: Idle): Pair<Float, Float> {
        if (mode == Idle.CATCH && !parted && !flying && winding < 0) {
            catchIn -= dt
            if (catchIn <= 0) {
                catchIn = 1.6f
                catchLeft = !catchLeft
                toss(catchLeft)
            }
        }
        if (winding >= 0) {
            winding += dt
            val back = sin(min(1f, winding / WIND_SECONDS) * PI.toFloat())
            if (winding >= WIND_SECONDS) {
                winding = -1f
                flying = true
                flown = 0f
                bubble.sx = 0f
                bubble.sy = 0f
                bubble.x = Float.NaN
                for (b in (if (bubbleGoesLeft) right else left).balls) {
                    b.vy -= 42
                    b.vx += if (bubbleGoesLeft) -24 else 24
                }
            }
            return if (bubbleGoesLeft) 0f to back else back to 0f
        }
        if (!flying) return NO_WIND
        flown = min(1f, flown + dt / FLY_SECONDS)
        val e = inOut(flown)
        val x = if (bubbleGoesLeft) 170 - 74 * e else 96 + 74 * e
        val y = (if (bubbleGoesLeft) 82 - 8 * e else 74 + 8 * e) - sin(flown * PI.toFloat()) * 76
        if (!bubble.x.isNaN()) {
            bubble.sx = (x - bubble.x) / dt
            bubble.sy = (y - bubble.y) / dt
        }
        bubble.x = x
        bubble.y = y
        bubble.r = 13 + sin(flown * PI.toFloat()) * 5
        if (flown >= 1) {
            (if (bubbleGoesLeft) left else right).balls.forEachIndexed { i, b ->
                val q = if (i > 0) .72f else 1.15f
                b.vy += 88 * q
                b.vx += (if (bubbleGoesLeft) -38 else 38) * q
            }
            flash = max(flash, .36f)
            flying = false
        }
        return NO_WIND
    }

    private fun moveSparks(dt: Float) = sparks.forEachIndexed { i, s ->
        val z = if (i == 1) 1f else -1f
        val x = s.homeX + apart * 60 * z + sin(t * .85f + s.phase) * 4.5f
        val y = s.homeY + cos(t * .95f + s.phase) * 7.5f
        s.vx += ((x - s.x) * 14 - s.vx * 3.6f - (s.y - 128) * swirl * 1.65f) * dt
        s.vy += ((y - s.y) * 14 - s.vy * 3.6f + (s.x - 128) * swirl * 1.65f) * dt
        s.x += s.vx * dt
        s.y += s.vy * dt
        val v = min(1f, dt * 11)
        s.sx += (s.vx - s.sx) * v
        s.sy += (s.vy - s.sy) * v
        // The triangles are light: they trail behind, and rise while the two sink.
        val much = sway.much * dancing
        s.swung.to(dt, sway.side(.3f + .06f * i) * much * 13 - 5 * chords * z, -much * (5 + 9 * drums) * (sway.weight(.16f + .1f * i) - .5f))
        s.tip = sway.side(.38f) * much * 13
        s.turning += ((s.homeTurn + s.sx * .12f - s.turn) * 10 - s.turning * 3.1f + swirl * 26) * dt
        s.turn += s.turning * dt
        val room = apart * 72
        if (s.x < 14 - room) { s.x = 14 - room; s.vx *= -.5f }
        if (s.x > 242 + room) { s.x = 242 + room; s.vx *= -.5f }
        if (s.y < 14) { s.y = 14f; s.vy *= -.5f }
        if (s.y > 242) { s.y = 242f; s.vy *= -.5f }
    }

    private fun keepIn(b: Ball) {
        val m = b.r * .5f + 4
        val room = apart * 44
        if (b.x < m - room) { b.x = m - room; b.vx *= -.45f }
        if (b.x > 256 - m + room) { b.x = 256 - m + room; b.vx *= -.45f }
        if (b.y < m) { b.y = m; b.vy *= -.45f }
        if (b.y > 256 - m) { b.y = 256 - m; b.vy *= -.45f }
    }

    /** After the spin each ball simply becomes its opposite one, so nothing jumps. */
    private fun trade() {
        for ((a, b) in OPPOSITE) {
            val one = left.balls[a]
            val two = right.balls[b]
            var k = one.x; one.x = two.x; two.x = k
            k = one.y; one.y = two.y; two.y = k
            k = one.vx; one.vx = two.vx; two.vx = k
            k = one.vy; one.vy = two.vy; two.vy = k
            k = one.sx; one.sx = two.sx; two.sx = k
            k = one.sy; one.sy = two.sy; two.sy = k
            k = one.r; one.r = two.r; two.r = k
        }
        swapped = !swapped
    }

    /** For less motion: how it stands when it holds still. */
    fun rest() {
        val w = if (parted) 1f else 0f
        act = Act.NONE
        lift = -1f
        winding = -1f
        flying = false
        specks.clear()
        swirl = 0f
        flash = 0f
        bass = 0f
        chords = 0f
        tune = 0f
        drums = 0f
        loud = 0f
        sway.rest()
        weights.fill(0f)
        weights[0] = 1f
        apart = w
        each { b, z -> b.rest(b.homeX + 57 * w * z) }
        sparks.forEachIndexed { i, s -> s.rest((if (i == 1) 60 else -60) * w) }
    }

    /** True while something bigger than its quiet life goes on. */
    val busy: Boolean get() = act != Act.NONE || flying || winding >= 0 || lift >= 0 || specks.isNotEmpty() || abs(swirl) > .3f

    companion object {
        const val SPIN_SECONDS = 1.1f
        private const val WIND_UP = .16f

        /** Where they stand. */
        private const val FLOOR = 216f

        /** From the start of a spin until the two pass each other. That moment belongs on the first beat of the bar. */
        const val SPIN_HALF_SECONDS = WIND_UP + (SPIN_SECONDS - WIND_UP) / 2
        private const val WIND_SECONDS = .44f
        private const val FLY_SECONDS = 1.38f
        private const val TAU = 6.2831855f
        private val NO_WIND = 0f to 0f
        private val OPPOSITE = listOf(0 to 3, 1 to 2, 2 to 1, 3 to 0, 4 to 4)
        private fun smooth(p: Float) = p * p * (3 - 2 * p)
        private fun inOut(p: Float) = if (p < .5f) 2 * p * p else 1 - (-2 * p + 2).pow(2) / 2
    }
}
