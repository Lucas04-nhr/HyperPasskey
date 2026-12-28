// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VersionsTest {
    @Test
    public void readsTheBuildNumberOfNightlies() {
        Versions.Build nightly = Versions.parseBuild("HyperPasskey-v0.6.1-nightly.657.apk");
        assertEquals(657L, nightly.code);
        assertEquals("0.6.1-nightly(657)", nightly.label());
    }

    @Test
    public void readsTheBuildNumberOfStableBuilds() {
        Versions.Build stable = Versions.parseBuild("HyperPasskey-v1.2.0-stable.1020.apk");
        assertEquals(1020L, stable.code);
        assertEquals("1.2.0-stable(1020)", stable.label());
    }

    @Test
    public void readsTheBuildNumberOfArchives() {
        assertEquals(1002L, Versions.parseBuild("HyperPasskey-v2.0.0-nightly.1002.zip").code);
        assertNull(Versions.parseBuild("HyperPasskey-mapping-v2.0.0-nightly.1002.zip"));
    }

    @Test
    public void nightliesComeBeforeTheirStableVersion() {
        String[] ascending = {"1.1.0-nightly", "1.1.0-stable", "1.2.0-nightly", "1.2.0-stable"};
        for (int i = 0; i < ascending.length; i++) {
            for (int j = 0; j < ascending.length; j++) {
                assertEquals(ascending[i] + " > " + ascending[j],
                        i > j, Versions.isNewer("v" + ascending[i], ascending[j], 1000));
            }
        }
    }

    @Test
    public void versionsWithoutASuffixAreStable() {
        assertTrue(Versions.isNewer("v1.2.1", "1.2.1-nightly", 1024));
        assertFalse(Versions.isNewer("v1.2.1", "1.2.1-stable", 1030));
        assertFalse(Versions.isNewer("1.2.1-stable", "1.2.1", 1030));
        assertTrue(Versions.isNewer("v1.2.1", "1.2.0-stable", 1020));
    }

    @Test
    public void localBuildsComeBeforeTheirStableVersion() {
        assertTrue(Versions.isNewer("v1.0.0", "1.0.0-debug", 1003));
        assertFalse(Versions.isNewer("v1.0.0", "1.0.1-debug", 1003));
        assertFalse(Versions.isNewer("v1.0.0-debug", "1.0.0-stable", 1003));
    }

    @Test
    public void publishedBuildsReplaceLocalBuildsWithTheSameNumber() {
        assertTrue(Versions.isNewerBuild(1003, "1.0.0-debug", 1003));
        assertTrue(Versions.isNewerBuild(1004, "1.0.0-debug", 1003));
        assertFalse(Versions.isNewerBuild(1002, "1.0.0-debug", 1003));
        assertFalse(Versions.isNewerBuild(1003, "1.0.0-nightly", 1003));
        assertFalse(Versions.isNewerBuild(1003, "1.0.0-stable", 1003));
        assertTrue(Versions.isNewer("1003-v1.0.0", "1.0.0-debug", 1003));
        assertFalse(Versions.isNewer("1003-v1.0.0", "1.0.0-nightly", 1003));
    }

    @Test
    public void ignoresOtherArtifacts() {
        assertNull(Versions.parseBuild("HyperPasskey-v1.0.0-debug.1003.apk"));
        assertNull(Versions.parseBuild("HyperPasskey-v0.6.1-nightly-debug.657.apk"));
        assertNull(Versions.parseBuild("HyperPasskey-v0.6.1-nightly.20261201.dad834a.apk"));
        assertNull(Versions.parseBuild("HyperPasskey-v0.6.1-nightly.20261201.apk"));
        assertNull(Versions.parseBuild("HyperPasskey-mapping-v0.6.1-nightly.657.apk"));
    }

    @Test
    public void comparesVersionNames() {
        assertTrue(Versions.isNewer("v0.6.10", "0.6.9", 601));
        assertTrue(Versions.isNewer("v0.7", "0.6.1", 601));
        assertFalse(Versions.isNewer("v0.6.1", "0.6.1", 601));
        assertFalse(Versions.isNewer("v0.6", "0.6.0", 600));
    }

    @Test
    public void codedTagsCompareTheVersionCode() {
        assertTrue(Versions.isNewer("700-v0.7.0", "0.6.1", 657));
        assertFalse(Versions.isNewer("601-v0.6.1", "0.6.1", 657));
        assertEquals("0.7.0(700)", Versions.label("700-v0.7.0"));
        assertEquals("v0.7.0", Versions.label("v0.7.0"));
    }

    @Test
    public void readsTheVersionNameOfTags() {
        assertEquals("0.7.0", Versions.name("700-v0.7.0"));
        assertEquals("0.7.0", Versions.name("v0.7.0"));
        assertEquals("0.7.0", Versions.name("v0.7.0-nightly"));
        assertEquals("0.7.0", Versions.name("v0.7.0-stable"));
        assertNull(Versions.name("nightly"));
    }

    @Test
    public void unknownTagIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> Versions.isNewer("nightly", "0.6.1", 601));
    }
}
