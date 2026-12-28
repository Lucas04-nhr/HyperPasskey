// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from Troubleshooting.java of Hyper eSIM.

package top.lucas04.hyperpasskey;

import java.util.EnumMap;
import java.util.Map;

/**
 * The checks of the troubleshooting page, in the order in which to fix them. Checks that only matter
 * for a feature are left out while that feature is turned off. No Android imports, so the JVM unit
 * tests cover it.
 */
final class Troubleshooting {
    enum Step { MODULE, SYSTEM_SCOPE, SYSTEM_HOOKS, APP_SCOPE, GOOGLE_SERVICES, PROVIDER }

    enum State {
        OK,
        FAILED,
        /** Not enough information, for example without root. */
        UNKNOWN,
        /** Depends on an earlier step that has to be fixed first. */
        BLOCKED
    }

    /** What is known about the phone. A null means that it is unknown. */
    static final class Facts {
        boolean moduleActive;
        boolean systemInScope;
        /** The hooks in system_server are those of this version. */
        boolean systemHooksCurrent;
        /** Whether every app whose feature is turned on is in the module scope. */
        Boolean appsInScope;
        /** A feature that uses Google Play services is turned on. */
        boolean needsGoogle;
        boolean googleEnabled;
        /** The provider features are turned on. */
        boolean needsProvider;
        /** Whether a preferred passkey provider is set and installed. */
        Boolean providerSet;
    }

    private Troubleshooting() {}

    static Map<Step, State> evaluate(Facts facts) {
        Map<Step, State> out = new EnumMap<>(Step.class);
        out.put(Step.MODULE, state(facts.moduleActive));
        out.put(Step.SYSTEM_SCOPE, after(facts.moduleActive, facts.systemInScope));
        out.put(Step.SYSTEM_HOOKS, after(facts.moduleActive && facts.systemInScope, facts.systemHooksCurrent));
        out.put(Step.APP_SCOPE, after(facts.moduleActive, facts.appsInScope));
        if (facts.needsGoogle) out.put(Step.GOOGLE_SERVICES, state(facts.googleEnabled));
        if (facts.needsProvider) out.put(Step.PROVIDER, state(facts.providerSet));
        return out;
    }

    /** The step to fix next: the failed one, otherwise the first unknown one, or null. */
    static Step nextProblem(Map<Step, State> states) {
        Step unknown = null;
        for (Map.Entry<Step, State> entry : states.entrySet()) {
            if (entry.getValue() == State.FAILED) return entry.getKey();
            if (entry.getValue() == State.UNKNOWN && unknown == null) unknown = entry.getKey();
        }
        return unknown;
    }

    private static State after(boolean ready, Boolean ok) {
        return ready ? state(ok) : State.BLOCKED;
    }

    private static State state(Boolean ok) {
        if (ok == null) return State.UNKNOWN;
        return ok ? State.OK : State.FAILED;
    }
}
