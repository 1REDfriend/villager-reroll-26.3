package com.joplayx.client.util;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.config.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.*;
import java.util.*;

public final class QuickSetup {
    public record Candidate(BlockPos pos,Workstation station) {}
    private static UUID selected;
    private static ClientLevel selectedWorld;
    private static int entityId=-1, highlightTicks;
    private static BlockPos highlightPos;
    public static boolean hasSelection() { return selected!=null; }
    public static int selectedEntityId() { return entityId; }
    public static Villager selected(Minecraft mc) {
        if(mc.level==null||mc.level!=selectedWorld) return null;
        var e=mc.level.getEntity(entityId);
        return e instanceof Villager v&&v.isAlive()&&v.getUUID().equals(selected)?v:null;
    }
    public static void clear() { VillagerRerollClient.CONTROLLER.clearVillagerSelection();previewVillager=null; selected=null;selectedWorld=null;entityId=-1;highlightPos=null;highlightTicks=0; }
    public static String profession(Villager v) {
        return v.getVillagerData().profession().unwrapKey().map(k->k.identifier().getPath()).orElse("");
    }
    public static List<Candidate> candidates(Minecraft mc,Villager v) {
        if(mc.level==null) return List.of();
        var result=new ArrayList<Candidate>();String profession=profession(v);
        for(var pos:BlockPos.betweenClosed(v.blockPosition().offset(-4,-2,-4),v.blockPosition().offset(4,2,4))) {
            for(var station:Workstation.values()) if((profession.equals("none")||profession.equals(station.profession))
                    &&mc.level.getBlockState(pos).is(station.block)) result.add(new Candidate(pos.immutable(),station));
        }
        result.sort(Comparator.comparingDouble(c->c.pos().distToCenterSqr(v.position())));
        return result;
    }
    /** True when no other villager that could own this workstation stands closer to it. */
    private static boolean owns(Minecraft mc,Villager v,BlockPos pos,Workstation station) {
        double own=pos.distToCenterSqr(v.position());
        return mc.level.getEntities(v,new AABB(pos).inflate(5),e->e instanceof Villager u&&u.isAlive()&&!u.isBaby()
                &&profession(u).equals(station.profession)&&pos.distToCenterSqr(u.position())<own).isEmpty();
    }
    /** The one workstation that clearly belongs to this villager, or null when the player has to choose. */
    public static Candidate resolve(Minecraft mc,Villager v) {
        var all=candidates(mc,v);
        if(mc.hitResult instanceof BlockHitResult hit) for(var c:all) if(c.pos().equals(hit.getBlockPos())) return c;
        var own=all.stream().filter(c->owns(mc,v,c.pos(),c.station())).toList();
        var saved=RerollerConfig.get().lecternPos();
        for(var c:own) if(c.pos().equals(saved)) return c;
        if(own.size()==1) return own.getFirst();
        // Several of the same kind: only a clearly closer one is safe to assume.
        if(own.size()>1&&own.get(0).station()==own.get(1).station()
                &&Math.sqrt(own.get(1).pos().distToCenterSqr(v.position()))-Math.sqrt(own.get(0).pos().distToCenterSqr(v.position()))>=0.75) return own.getFirst();
        return null;
    }
    /**
     * Points the saved workstation spot at the villager about to be rerolled, so that walking to another
     * villager never breaks the previous one's workstation. Returns false when the player has to choose.
     */
    public static boolean pairWorkstation(Minecraft mc,Villager v) {
        var cfg=RerollerConfig.get();var pos=cfg.lecternPos();var station=Workstation.from(cfg.workstation);
        boolean near=pos!=null&&Math.abs(pos.getX()-v.getBlockX())<=4&&Math.abs(pos.getY()-v.getBlockY())<=2&&Math.abs(pos.getZ()-v.getBlockZ())<=4;
        String profession=profession(v);
        boolean fits=near&&(profession.equals("none")||profession.equals(station.profession))
                &&(mc.level.getBlockState(pos).isAir()||mc.level.getBlockState(pos).is(station.block))&&owns(mc,v,pos,station);
        if(fits) return true;
        var found=resolve(mc,v);
        if(found!=null){cfg.workstation=found.station().id;cfg.setLecternPos(found.pos());RerollerConfig.save();return true;}
        // Without a saved spot, or with a blocked one nearby, the normal checks explain what is missing.
        return pos==null||near;
    }
    public static boolean eligible(Villager v) {
        return v.isAlive()&&!v.isBaby()&&v.getVillagerData().level()==1&&!profession(v).equals("nitwit");
    }
    private static void notice(Minecraft mc,String key,Object... args) { mc.gui.hud.setOverlayMessage(Text.tr(key,args),false); }

    /** One press locks onto the villager in view, or the nearest one. Pressing again on it unlocks. */
    public static void toggleLock(Minecraft mc) { lock(mc,true); }
    public static void lock(Minecraft mc,boolean toggle) {
        if(mc.player==null||mc.level==null) return;
        VillagerRerollClient.CONTROLLER.pauseForConfig(mc);
        var v=NearbyVillagers.aimed(mc);
        if(v==null) v=NearbyVillagers.focus(mc);
        if(v!=null) {
            if(toggle&&v==selected(mc)) { clear();notice(mc,"lock.off");return; }
            if(!eligible(v)) { notice(mc,"setup.ineligible");return; }
            var station=resolve(mc,v);
            if(station!=null&&confirm(mc,v,station)) { notice(mc,"lock.on",NearbyVillagers.name(v),station.station().block.getName());return; }
            mc.gui.setScreen(new SetupScreen(null,v));return;
        }
        if(mc.hitResult instanceof BlockHitResult hit) {
            for(var s:Workstation.values()) if(mc.level.getBlockState(hit.getBlockPos()).is(s.block)) {
                clear(); var cfg=RerollerConfig.get(); cfg.workstation=s.id;cfg.setLecternPos(hit.getBlockPos());
                RerollerConfig.save();preview(null,hit.getBlockPos());
                notice(mc,"setup.block",s.block.getName());return;
            }
        }
        notice(mc,"setup.aim");
    }
    public static boolean confirm(Minecraft mc,Villager v,Candidate c) {
        if(mc.level==null||mc.player==null||mc.level.getEntity(v.getId())!=v||!v.isAlive()
                ||v.isBaby()||v.getVillagerData().level()!=1||!mc.level.getBlockState(c.pos()).is(c.station().block)) return false;
        var profession=profession(v);
        if(!profession.equals("none")&&!profession.equals(c.station().profession)) return false;
        selected=v.getUUID();entityId=v.getId();selectedWorld=mc.level;
        var cfg=RerollerConfig.get();cfg.workstation=c.station().id;cfg.setLecternPos(c.pos());
        RerollerConfig.save();preview(v,c.pos());return true;
    }
    public static void preview(Villager v,BlockPos pos) {
        highlightPos=pos;highlightTicks=160;
        previewVillager=v;
    }
    private static Villager previewVillager;
    public static void tick(Minecraft mc) {
        if(mc.player==null||mc.level==null) { clear();previewVillager=null;return; }
        if(selectedWorld!=null&&selectedWorld!=mc.level) clear();
        if(highlightTicks<=0) return;
        if(highlightTicks--%5!=0) return;
        if(highlightPos!=null) for(int i=0;i<4;i++) {
            double x=highlightPos.getX()+((i&1)==0?.05:.95),z=highlightPos.getZ()+((i&2)==0?.05:.95);
            mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER,x,highlightPos.getY()+1.1,z,0,0,0);
        }
        if(previewVillager!=null&&previewVillager.isAlive()&&mc.level.getEntity(previewVillager.getId())==previewVillager)
            mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER,previewVillager.getX(),previewVillager.getY()+2.1,previewVillager.getZ(),0,0,0);
    }
}
