package io.github.deanalvero.peace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.github.deanalvero.peace.internal.Op
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.PlayerProfile
import io.github.deanalvero.peace.internal.Scalar
import io.github.deanalvero.peace.internal.Variables

public abstract class RcPlayerFeature(public val key: Key) {
    public class Key(public val name: String) {
        override fun toString(): String = "RcPlayerFeature.Key($name)"
    }

    public abstract val opcodes: Set<Int>
    public open val profiles: Int get() = 0

    @Composable
    public open fun Install(scope: RcFeatureDocumentScope) {}

    public open fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean = false

    override fun toString(): String = key.name
}

public class RcFeatureDocumentScope internal constructor(
    internal val player: Playback,
    internal val host: RemotePlayerHost,
    public val trustedContent: Boolean,
) {
    public val document: CoreDocument get() = player.document
    public val remoteContext: StateUpdater get() = player
    public fun containsOperation(opcode: Int): Boolean = opcode in player.scene.operations
}

public class RcFeatureOperation internal constructor(public val opcode: Int, public val id: Int)

public class RcFeatureDrawScope internal constructor(
    public val drawScope: DrawScope,
    public val remoteContext: StateUpdater,
    private val variables: Variables,
    private val draw: () -> Unit,
) {
    internal var painted = false
        private set

    public fun float(id: Int): Float = variables.number(Scalar.reference(id))
    public fun int(id: Int): Int = variables.int(id)

    public fun paintDefault(): Boolean {
        if (!painted) {
            painted = true
            draw()
        }
        return true
    }
}

public class RcPlayerFeatureSet(features: List<RcPlayerFeature>) {
    public constructor(vararg features: RcPlayerFeature) : this(features.asList())

    public val features: List<RcPlayerFeature> =
        features.asReversed().distinctBy { it.key }.asReversed()
    public val profiles: Int = this.features.fold(BuiltInProfiles) { mask, feature -> mask or feature.profiles }

    public operator fun plus(other: RcPlayerFeatureSet): RcPlayerFeatureSet =
        RcPlayerFeatureSet(features + other.features)

    public fun unsupportedOpcodes(profileMask: Int): Set<Int> = buildSet {
        add(Op.MatrixExpression.code)
        add(Op.MatrixVector.code)
        add(Op.Particles.code)
        add(Op.ParticleLoop.code)
        val family = profileMask and 0x300
        if (family != 0) {
            add(Op.MatrixPath.code)
            add(Op.ParticleCompare.code)
            if (profileMask and 2 != 0) add(Op.RootBehavior.code)
            if (profileMask and 1 != 0) {
                for (op in experimental) add(op.code)
                if (family == PlayerProfile) {
                    add(Op.PropertyBundle.code)
                    add(Op.PropertyLookup.code)
                    add(Op.PropertyListener.code)
                }
            }
        }
        for (feature in features) removeAll(feature.opcodes)
    }

    internal fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean =
        features.any { it.paint(op, scope) || scope.painted }

    override fun equals(other: Any?): Boolean =
        this === other || other is RcPlayerFeatureSet && features == other.features

    override fun hashCode(): Int = features.hashCode()

    override fun toString(): String = "RcPlayerFeatureSet($features)"

    public companion object {
        public const val BuiltInProfiles: Int = PlayerProfile
        public val Empty: RcPlayerFeatureSet = RcPlayerFeatureSet(emptyList())
        private val experimental = listOf(
            Op.Compute, Op.PathClipModifier, Op.Reference, Op.Include, Op.Define, Op.Expand, Op.Argument,
            Op.Block, Op.ForEach, Op.Sound, Op.SoundExpression, Op.PlaySound, Op.AddMesh, Op.DrawMesh,
            Op.MatrixMesh, Op.Mesh3D, Op.Camera, Op.Matrix3D, Op.Draw3D, Op.Paint3D, Op.Lights,
            Op.Surface3D, Op.Texture, Op.Primitive, Op.VectorExpression,
        )
    }
}

public object MatrixFeature : RcPlayerFeature(Key("Matrix")) {
    override val opcodes: Set<Int> = setOf(Op.MatrixExpression.code, Op.MatrixVector.code, Op.MatrixPath.code)
    override fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean =
        op.opcode in opcodes && scope.paintDefault()
}

public object ParticlesFeature : RcPlayerFeature(Key("Particles")) {
    override val opcodes: Set<Int> = setOf(Op.Particles.code, Op.ParticleLoop.code, Op.ParticleCompare.code)
    override fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean =
        op.opcode in opcodes && scope.paintDefault()
}

public object MeshFeature : RcPlayerFeature(Key("Mesh")) {
    override val opcodes: Set<Int> = setOf(Op.AddMesh.code, Op.DrawMesh.code, Op.MatrixMesh.code)
    override val profiles: Int = 1
    override fun paint(op: RcFeatureOperation, scope: RcFeatureDrawScope): Boolean =
        op.opcode in opcodes && scope.paintDefault()
}

public class SoundFeature private constructor() : RcPlayerFeature(Key("Sound")) {
    override val opcodes: Set<Int> = setOf(Op.Sound.code, Op.SoundExpression.code, Op.PlaySound.code)
    override val profiles: Int = 1

    public companion object {
        public val Default: SoundFeature = SoundFeature()
    }
}

public object SensorFeature : RcPlayerFeature(Key("Sensor")) {
    override val opcodes: Set<Int> = emptySet()

    @Composable
    override fun Install(scope: RcFeatureDocumentScope) {
        for (id in scope.player.scene.systemIds) {
            if (id !in 17..26) continue
            key(id) {
                val reading = scope.host.sensor(RemoteSensor.entries[id - 17])?.takeIf(Float::isFinite)
                SideEffect { scope.player.publish(id, reading) }
                DisposableEffect(scope) { onDispose { scope.player.publish(id, null) } }
            }
        }
    }
}

public object RcPlayerFeatures {
    public val All: List<RcPlayerFeature> =
        listOf(MatrixFeature, ParticlesFeature, MeshFeature, SoundFeature.Default, SensorFeature)

    public fun forProfiles(profileMask: Int): RcPlayerFeatureSet =
        RcPlayerFeatureSet(All.filter { it.profiles and profileMask == it.profiles })
}
