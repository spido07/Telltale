package app.veyl.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPolicyTest {
    @Test fun animatesNormally() = assertTrue(MotionPolicy.allowed(powerSave = false, animatorScale = 1f))
    @Test fun batterySaverStopsAnimation() = assertFalse(MotionPolicy.allowed(powerSave = true, animatorScale = 1f))
    @Test fun systemAnimationsOffStopsAnimation() = assertFalse(MotionPolicy.allowed(powerSave = false, animatorScale = 0f))
    @Test fun slowerSystemScaleStillAnimates() = assertTrue(MotionPolicy.allowed(powerSave = false, animatorScale = 0.5f))
}
