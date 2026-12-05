package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CompanyTest {
    @Test fun fromCertificateOrganisation() {
        assertEquals("Samsung", Company.fromCert("CN=Samsung Cert, OU=DMC, O=Samsung Corporation, L=Suwon, C=KR"))
        assertEquals("Google", Company.fromCert("CN=Android, OU=Android, O=Google Inc., L=Mountain View, C=US"))
        assertEquals("WhatsApp", Company.fromCert("CN=Brian Acton, OU=Engineering, O=WhatsApp Inc., C=US"))
        assertNull(Company.fromCert("CN=Unknown"))
        assertNull(Company.fromCert(null))
    }

    @Test fun aospTestKeyIsNotACompany() {
        assertNull(Company.fromCert("CN=Android, OU=Android, O=Android, L=Mountain View, C=US"))
    }

    @Test fun fromPackagePrefix() {
        assertEquals("Samsung", Company.fromPackage("com.samsung.android.smartface"))
        assertEquals("Samsung", Company.fromPackage("com.sec.android.app.camera"))
        assertEquals("Google", Company.fromPackage("com.google.android.as"))
        assertEquals("Xiaomi", Company.fromPackage("com.miui.securitycenter"))
        assertEquals("OPPO / realme", Company.fromPackage("com.coloros.safecenter"))
        assertEquals("Meta", Company.fromPackage("com.facebook.katana"))
        assertNull(Company.fromPackage("org.fdroid.fdroid"))
    }

    @Test fun platformAppsBelongToThePhoneMaker() {
        assertEquals("Samsung", Company.of("com.android.systemui", null, platform = true, manufacturer = "samsung"))
        assertEquals("Samsung", Company.of("com.foo", "O=Samsung Electronics", platform = false, manufacturer = "Google"))
        assertEquals("Google", Company.of("com.google.android.as", null, platform = false, manufacturer = "samsung"))
    }

    @Test fun knownFeatures() {
        assertNotNull(KnownFeatures.purpose("com.samsung.android.smartface", "CAMERA"))
        assertNotNull(KnownFeatures.purpose("com.google.android.as", "CAMERA"))
        assertNull(KnownFeatures.purpose("com.samsung.android.smartface", "MIC"))
        assertNull(KnownFeatures.purpose("com.random.app", "CAMERA"))
    }
}
