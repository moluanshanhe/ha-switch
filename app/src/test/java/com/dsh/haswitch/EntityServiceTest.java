package com.dsh.haswitch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EntityServiceTest {

    private static Prefs.Entity entity(String id, String action) {
        Prefs.Entity e = new Prefs.Entity();
        e.id = id;
        e.action = action;
        return e;
    }

    @Test public void defaultServiceMapsSpecialDomains() {
        assertEquals("switch.toggle", entity("switch.desk", Prefs.ACTION_TOGGLE).defaultService());
        assertEquals("light.turn_on", entity("light.living", Prefs.ACTION_TURN_ON).defaultService());
        assertEquals("scene.turn_on", entity("scene.movie", Prefs.ACTION_TOGGLE).defaultService());
        assertEquals("button.press", entity("button.reboot", Prefs.ACTION_TOGGLE).defaultService());
        assertEquals("input_button.press", entity("input_button.bell", Prefs.ACTION_TURN_OFF).defaultService());
        assertEquals("homeassistant.toggle", entity("group.all_lights", Prefs.ACTION_TOGGLE).defaultService());
        assertEquals("cover.open_cover", entity("cover.curtain", Prefs.ACTION_TURN_ON).defaultService());
        assertEquals("cover.close_cover", entity("cover.curtain", Prefs.ACTION_TURN_OFF).defaultService());
        assertEquals("cover.toggle", entity("cover.curtain", Prefs.ACTION_TOGGLE).defaultService());
        assertEquals("valve.open_valve", entity("valve.water", Prefs.ACTION_TURN_ON).defaultService());
        assertEquals("valve.close_valve", entity("valve.water", Prefs.ACTION_TURN_OFF).defaultService());
        assertEquals("lock.unlock", entity("lock.front", Prefs.ACTION_TURN_ON).defaultService());
        assertEquals("lock.lock", entity("lock.front", Prefs.ACTION_TURN_OFF).defaultService());
        assertEquals("vacuum.start", entity("vacuum.roborock", Prefs.ACTION_TURN_ON).defaultService());
        assertEquals("vacuum.return_to_base", entity("vacuum.roborock", Prefs.ACTION_TURN_OFF).defaultService());
        assertEquals("homeassistant.toggle", entity("invalid_id", Prefs.ACTION_TOGGLE).defaultService());

        Prefs.Entity custom = entity("light.living", Prefs.ACTION_CUSTOM);
        custom.service = "notify.mobile_app";
        assertEquals("notify.mobile_app", custom.effectiveService());
    }

    @Test public void shouldAutoInjectEntityIdSkipsNonEntityServices() {
        assertTrue(HaApi.shouldAutoInjectEntityId("light", "turn_on", Prefs.ACTION_TOGGLE));
        assertTrue(HaApi.shouldAutoInjectEntityId("light", "turn_on", Prefs.ACTION_CUSTOM));
        assertTrue(HaApi.shouldAutoInjectEntityId("script", "turn_on", Prefs.ACTION_CUSTOM));

        assertFalse(HaApi.shouldAutoInjectEntityId("notify", "mobile_app", Prefs.ACTION_CUSTOM));
        assertFalse(HaApi.shouldAutoInjectEntityId("shell_command", "wake_pc", Prefs.ACTION_CUSTOM));
        assertFalse(HaApi.shouldAutoInjectEntityId("script", "good_night", Prefs.ACTION_CUSTOM));
    }

    @Test public void activeStateAndDisplayStateMappings() {
        assertTrue(HaTileService.isActiveState("on"));
        assertTrue(HaTileService.isActiveState("unlocked"));
        assertTrue(HaTileService.isActiveState("cleaning"));
        assertTrue(HaTileService.isActiveState("heating"));

        assertFalse(HaTileService.isActiveState("off"));
        assertFalse(HaTileService.isActiveState("locked"));
        assertFalse(HaTileService.isActiveState("unavailable"));
        assertFalse(HaTileService.isActiveState(null));

        assertEquals("开启", HaWidgetProvider.displayState("on"));
        assertEquals("关闭", HaWidgetProvider.displayState("off"));
        assertEquals("离线", HaWidgetProvider.displayState("unavailable"));
        assertEquals("已锁", HaWidgetProvider.displayState("locked"));
        assertEquals("未锁", HaWidgetProvider.displayState("unlocked"));
        assertEquals("清扫中", HaWidgetProvider.displayState("cleaning"));
        assertEquals("23.5", HaWidgetProvider.displayState("23.5"));
    }
}
