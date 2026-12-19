package com.example.waypointwalker;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class WaypointWalker implements ClientModInitializer {
    private static final int WAIT_TICKS = 200; // 10 секунд
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("waypointwalker", "main"));

    private final List<Vec3> points = new ArrayList<>();
    private boolean walking = false;
    private boolean loop = true; // true: после последней точки идём к первой
    private int target = 0;
    private int waitTicks = 0;

    private KeyMapping addKey, removeKey, toggleKey, loopKey;

    @Override
    public void onInitializeClient() {
        addKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointwalker.add", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY));
        removeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointwalker.remove", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY));
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointwalker.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY));
        loopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointwalker.loop", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) { walking = false; return; }

        while (addKey.consumeClick()) {
            points.add(Vec3.atBottomCenterOf(p.blockPosition()));
            msg(p, "Точка #" + points.size() + " установлена");
        }

        while (removeKey.consumeClick()) {
            int i = pointUnderPlayer(p);
            if (i >= 0) {
                points.remove(i);
                if (target >= points.size()) target = 0;
                msg(p, "Точка удалена");
            } else {
                msg(p, "Встань на точку, чтобы удалить её");
            }
        }

        while (loopKey.consumeClick()) {
            loop = !loop;
            msg(p, loop ? "По кругу: ВКЛ (после последней идём к первой)"
                        : "По кругу: ВЫКЛ (остановка на последней)");
        }

        while (toggleKey.consumeClick()) {
            if (walking) {
                walking = false;
                release(mc);
                msg(p, "Ходьба остановлена");
            } else if (points.isEmpty()) {
                msg(p, "Нет точек");
            } else {
                walking = true;
                target = 0;
                waitTicks = 0;
                msg(p, "Ходьба запущена");
            }
        }

        // зелёные частицы над точками
        if (mc.level.getGameTime() % 5 == 0) {
            for (Vec3 v : points) {
                mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                        v.x, v.y + 0.3, v.z, 0, 0.02, 0);
            }
        }

        if (walking) walk(mc, p);
    }

    private void walk(Minecraft mc, LocalPlayer p) {
        if (points.isEmpty()) { walking = false; release(mc); return; }
        if (target >= points.size()) target = 0;

        if (waitTicks > 0) {
            release(mc);
            if (--waitTicks == 0) {
                if (target == points.size() - 1 && !loop) {
                    walking = false;
                    msg(p, "Маршрут завершён");
                } else {
                    target = (target + 1) % points.size(); // от последней к первой
                }
            }
            return;
        }

        Vec3 t = points.get(target);
        double dx = t.x - p.getX();
        double dz = t.z - p.getZ();

        if (Math.sqrt(dx * dx + dz * dz) < 0.4) {
            waitTicks = WAIT_TICKS;
            release(mc);
            return;
        }

        float yaw = (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        p.setYRot(yaw);
        mc.options.keyUp.setDown(true);
        mc.options.keyJump.setDown(p.horizontalCollision && p.onGround());
    }

    private void release(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
    }

    private int pointUnderPlayer(LocalPlayer p) {
        for (int i = 0; i < points.size(); i++) {
            Vec3 v = points.get(i);
            double dx = v.x - p.getX(), dz = v.z - p.getZ();
            if (Math.sqrt(dx * dx + dz * dz) < 0.7 && Math.abs(v.y - p.getY()) < 1.0) return i;
        }
        return -1;
    }

    private void msg(LocalPlayer p, String s) {
        p.displayClientMessage(Component.literal(s), true);
    }
}
