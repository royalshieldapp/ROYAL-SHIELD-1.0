package com.royalshield.app

import com.royalshield.app.features.networktools.benchmarkDnsError
import org.junit.Assert.*
import org.junit.Test

class DnsBenchmarkTest {
    @Test fun acceptsAnActualAddressRecord() {
        assertNull(benchmarkDnsError("""{"Status":0,"Answer":[{"type":1,"data":"192.0.2.9"}]}"""))
    }

    @Test fun httpSuccessDoesNotOverrideDnsFailure() {
        assertEquals("Domain not found", benchmarkDnsError("""{"Status":3}"""))
        assertEquals("DNS status 2", benchmarkDnsError("""{"Status":2}"""))
    }

    @Test fun missingAnswerOrAliasAloneIsNotAnAddress() {
        assertNotNull(benchmarkDnsError("""{"Status":0}"""))
        assertNotNull(benchmarkDnsError("""{"Status":0,"Answer":[{"type":5,"data":"example.org"}]}"""))
    }

    @Test fun invalidPayloadCannotProduceLatency() {
        listOf("", "{}", "<html>", """{"Status":0,"Answer":[{"type":1,"data":"999.0.0.1"}]}""")
            .forEach { assertNotNull(benchmarkDnsError(it)) }
    }
}
