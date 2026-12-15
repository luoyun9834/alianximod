package com.bslx.XueXiMod.npc.daozhang;

import com.bslx.XueXiMod.shu.technique.release.WaterSegment;
import com.bslx.XueXiMod.shu.technique.release.deflection.CaptureRoute;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionAttack;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionHost;
import com.bslx.XueXiMod.shu.technique.release.deflection.DeflectionHosts;
import com.bslx.XueXiMod.shu.technique.release.deflection.HostContact;
import com.bslx.XueXiMod.shu.technique.release.deflection.HostKey;
import com.bslx.XueXiMod.shu.technique.release.deflection.hosts.WeepingDeflectionHost;
import com.bslx.XueXiMod.shu.technique.release.deflection.hosts.WeepingDownflowRoute;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/** 道长水帘的下引宿主。几何直接复用垂丝薄盒，账户和敌对过滤单独处理。 */
final class DaozhangCurtainDeflectionHost implements DeflectionHost {
    private final DaozhangWaterCurtainEntity curtain;
    private final HostKey hostKey;
    private boolean open;

    DaozhangCurtainDeflectionHost(DaozhangWaterCurtainEntity curtain) {
        this.curtain = curtain;
        this.hostKey = new HostKey(curtain.getUUID(), 0L);
    }

    void sync() {
        if (this.active()) {
            DeflectionHosts.register(this);
            this.open = true;
            return;
        }
        this.close();
    }

    void close() {
        if (!this.open) {
            return;
        }
        DeflectionHosts.unregister(this.hostKey);
        this.open = false;
    }

    @Override
    public UUID ownerId() {
        return this.curtain.casterId();
    }

    @Override
    public HostKey key() {
        return this.hostKey;
    }

    @Override
    public ServerLevel level() {
        return this.curtain.level() instanceof ServerLevel level ? level : null;
    }

    @Override
    public boolean active() {
        ServerLevel level = this.level();
        DaozhangEntity caster = this.curtain.caster();
        return level != null && caster != null && !this.curtain.isRemoved() && this.curtain.isAlive()
                && WeepingDeflectionHost.usable(this.curtain.currentSegment())
                && DaozhangWaterAccount.ownerUsable(level, caster.getUUID());
    }

    @Override
    public boolean eligible(DeflectionAttack attack) {
        return DaozhangWaterThreats.accepts(this.curtain.caster(), attack);
    }

    @Override
    public Optional<HostContact> intersect(Vec3 from, Vec3 toward, double projectileRadius, long gameTick) {
        if (!this.active()) {
            return Optional.empty();
        }
        return WeepingDeflectionHost.contact(this, this.curtain.currentSegment(), from, toward, projectileRadius);
    }

    @Override
    public boolean covers(Vec3 point, double projectileRadius, long gameTick) {
        return this.active() && WeepingDeflectionHost.coversPoint(this.curtain.currentSegment(), point, projectileRadius);
    }

    @Override
    public CaptureRoute route(HostContact contact, Vec3 incomingVelocity, long gameTick) {
        Vec3 point = contact == null || contact.point() == null ? this.curtain.position() : contact.point();
        Vec3 exit = WeepingDeflectionHost.horizontalAhead(this.curtain.currentSegment().ahead());
        if (exit == null) {
            exit = new Vec3(0.0D, 0.0D, 1.0D);
        }
        return WeepingDownflowRoute.open(point, exit, gameTick, this::segmentNow, this::routeOpen);
    }

    private WaterSegment segmentNow() {
        return this.curtain.currentSegment();
    }

    private boolean routeOpen(long gameTick) {
        return this.active();
    }
}
