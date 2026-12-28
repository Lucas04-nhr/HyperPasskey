// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from DeviceStatusActivity.java of Hyper eSIM.

package top.lucas04.hyperpasskey;

import android.os.Build;
import java.util.Arrays;
import java.util.List;

/** The phone, the module and the current credential providers; opened from the settings tab. */
public final class SystemStatusActivity extends InfoPageActivity {
    @Override
    String pageTitle() {
        return getString(R.string.row_status);
    }

    @Override
    List<Section> load() {
        ModuleStatus status = ModuleStatus.read((App) getApplication());
        String framework = status.framework == null ? getString(R.string.hooks_inactive) : status.framework;
        Section device = new Section(getString(R.string.section_device))
                .line(getString(R.string.info_device), Build.MANUFACTURER + " " + Build.MODEL, null, false)
                .line(getString(R.string.info_android),
                        getString(R.string.info_android_value, Build.VERSION.RELEASE, Build.VERSION.SDK_INT), null, true)
                .line(getString(R.string.info_build), Build.DISPLAY, null, true)
                .line(getString(R.string.info_module), AboutInfo.versionName(this), null, true)
                .line(getString(R.string.info_framework), framework, null, false);
        Section system = new Section(getString(R.string.section_system))
                .line(getString(R.string.info_hooks), getString(hooksText(status.hooks)),
                        status.hooks == ModuleStatus.Hooks.CURRENT, false)
                .line(getString(R.string.info_passkey),
                        SystemInfo.label(this, SystemInfo.passkeyProvider(this)), null, false)
                .line(getString(R.string.info_autofill),
                        SystemInfo.label(this, SystemInfo.autofillProvider(this)), null, false)
                .line(getString(R.string.info_file_manager),
                        getString(SystemInfo.isInstalled(this, SystemInfo.FILE_MANAGER)
                                ? R.string.installed : R.string.not_installed), null, false);
        return Arrays.asList(device, system);
    }

    private static int hooksText(ModuleStatus.Hooks hooks) {
        switch (hooks) {
            case INACTIVE:
                return R.string.hooks_inactive;
            case CURRENT:
                return R.string.hooks_current;
            case OUTDATED:
                return R.string.hooks_outdated;
            case NOT_IN_SCOPE:
                return R.string.hooks_not_in_scope;
            default:
                return R.string.hooks_not_loaded;
        }
    }
}
