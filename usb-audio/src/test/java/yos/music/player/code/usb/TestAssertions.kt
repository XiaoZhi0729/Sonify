package yos.music.player.code.usb

internal object TestAssertions {
    fun assertEquals(expected: Any?, actual: Any?, message: String? = null) = org.junit.Assert.assertEquals(message, expected, actual)
    fun assertEquals(expected: Double, actual: Double, delta: Double, message: String? = null) = org.junit.Assert.assertEquals(message, expected, actual, delta)
    fun assertTrue(value: Boolean, message: String? = null) = org.junit.Assert.assertTrue(message, value)
    fun assertFalse(value: Boolean, message: String? = null) = org.junit.Assert.assertFalse(message, value)
    fun assertNull(value: Any?, message: String? = null) = org.junit.Assert.assertNull(message, value)
    fun assertNotNull(value: Any?, message: String? = null) = org.junit.Assert.assertNotNull(message, value)
    fun assertArrayEquals(expected: ByteArray, actual: ByteArray, message: String? = null) = org.junit.Assert.assertArrayEquals(message, expected, actual)
}
