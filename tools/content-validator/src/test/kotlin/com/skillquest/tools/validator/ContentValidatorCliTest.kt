package com.skillquest.tools.validator

import com.skillquest.core.content.ContentPackValidator
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentValidatorCliTest {
    @Test
    fun validatorRejectsMalformedJsonAndValidatesStructure() {
        val validator = ContentPackValidator()
        val malformed = validator.validateJson("{ not-valid-json }")
        assertFalse(malformed.isValid)
        assertTrue(malformed.errors.first().contains("JSON schema parse error"))
    }
}
