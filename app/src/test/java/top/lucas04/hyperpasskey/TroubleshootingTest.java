// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.util.Map;
import org.junit.Test;
import top.lucas04.hyperpasskey.Troubleshooting.Facts;
import top.lucas04.hyperpasskey.Troubleshooting.State;
import top.lucas04.hyperpasskey.Troubleshooting.Step;

public class TroubleshootingTest {
    private static Facts working() {
        Facts facts = new Facts();
        facts.moduleActive = true;
        facts.systemInScope = true;
        facts.systemHooksCurrent = true;
        facts.appsInScope = true;
        facts.needsGoogle = true;
        facts.googleEnabled = true;
        facts.needsProvider = true;
        facts.providerSet = true;
        return facts;
    }

    private static Step next(Facts facts) {
        return Troubleshooting.nextProblem(Troubleshooting.evaluate(facts));
    }

    @Test
    public void nothingToDoWhenEverythingWorks() {
        assertNull(next(working()));
    }

    @Test
    public void everythingWaitsForTheModule() {
        Facts facts = working();
        facts.moduleActive = false;
        Map<Step, State> states = Troubleshooting.evaluate(facts);
        assertEquals(State.BLOCKED, states.get(Step.SYSTEM_SCOPE));
        assertEquals(State.BLOCKED, states.get(Step.SYSTEM_HOOKS));
        assertEquals(State.BLOCKED, states.get(Step.APP_SCOPE));
        assertEquals(Step.MODULE, Troubleshooting.nextProblem(states));
    }

    @Test
    public void hooksWaitForTheScopeButAppsDoNot() {
        Facts facts = working();
        facts.systemInScope = false;
        facts.systemHooksCurrent = false;
        facts.appsInScope = false;
        Map<Step, State> states = Troubleshooting.evaluate(facts);
        assertEquals(State.BLOCKED, states.get(Step.SYSTEM_HOOKS));
        assertEquals(State.FAILED, states.get(Step.APP_SCOPE));
        assertEquals(Step.SYSTEM_SCOPE, Troubleshooting.nextProblem(states));
    }

    @Test
    public void featuresThatAreOffNeedNothing() {
        Facts facts = working();
        facts.needsGoogle = false;
        facts.googleEnabled = false;
        facts.needsProvider = false;
        facts.providerSet = false;
        Map<Step, State> states = Troubleshooting.evaluate(facts);
        assertFalse(states.containsKey(Step.GOOGLE_SERVICES));
        assertFalse(states.containsKey(Step.PROVIDER));
        assertNull(Troubleshooting.nextProblem(states));
    }

    @Test
    public void aFailureComesBeforeSomethingUnknown() {
        Facts facts = working();
        facts.appsInScope = null;
        assertEquals(Step.APP_SCOPE, next(facts));
        facts.providerSet = false;
        assertEquals(Step.PROVIDER, next(facts));
    }
}
