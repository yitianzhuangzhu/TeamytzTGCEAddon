package com.teamytz.tgceaddon.commands;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.entities.projectiles.BlockPenetration;
import com.teamytz.tgceaddon.nuke.NukeDetonation;
import com.teamytz.tgceaddon.nuke.ShockwaveEvent;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 核弹重做（docs/18）调试命令，仅 op 可用：
 *
 * <pre>
 *   /tgcenuke            在准星指向的方块处触发一次核弹（size 用配置值）
 *   /tgcenuke &lt;size&gt;     覆盖 coreExplosionSize（1~64），便于测试不同当量
 * </pre>
 *
 * <p>无准星命中时打到脚下/自身位置。会打印本次是否允许方块破坏（安全模式）与事件 id。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class CommandNukeTest extends CommandBase {

    @SubscribeEvent
    public static void onServerStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandNukeTest());
    }

    @Override
    public String getName() {
        return "tgcenuke";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/tgcenuke [size] - 在准星指向处触发一次核弹（调试，需 op；size 覆盖 coreExplosionSize）";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!ConfigHandler.nukeEnabled) {
            sender.sendMessage(new TextComponentString("§c[核弹] nukeEnabled=false（配置 config/tgceaddon.cfg 的 [核弹] 分类），未触发"));
            return;
        }
        float sizeOverride = -1.0F;
        if (args.length >= 1) {
            sizeOverride = (float) parseDouble(args[0], 1.0D, 64.0D);
        }
        World world = sender.getEntityWorld();
        if (world == null || world.isRemote) {
            return;
        }
        double x;
        double y;
        double z;
        EntityPlayer player = (sender instanceof EntityPlayer) ? (EntityPlayer) sender : null;
        if (player != null) {
            Vec3d eyes = player.getPositionEyes(1.0F);
            Vec3d end = eyes.add(player.getLookVec().scale(128.0D));
            RayTraceResult hit = world.rayTraceBlocks(eyes, end, false, true, false);
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
                x = hit.hitVec.x;
                y = hit.hitVec.y;
                z = hit.hitVec.z;
            } else {
                x = player.posX;
                y = player.posY;
                z = player.posZ;
            }
        } else {
            BlockPos pos = sender.getPosition();
            x = pos.getX() + 0.5D;
            y = pos.getY() + 0.5D;
            z = pos.getZ() + 0.5D;
        }

        ShockwaveEvent ev = NukeDetonation.detonate(world, player, null, x, y, z, sizeOverride);
        if (ev == null) {
            sender.sendMessage(new TextComponentString("§e[核弹] 本次核爆未执行（被 onExplosionStart 取消或世界异常），详见日志"));
            return;
        }
        boolean destruction = BlockPenetration.canBreakBlocks(player);
        float size = sizeOverride > 0.0F ? sizeOverride : ConfigHandler.nukeCoreExplosionSize;
        String msg = String.format("§a[核弹] 已触发事件 #%d: pos=(%.1f,%.1f,%.1f) size=%.1f rCore=%.1f rIgnite=%.1f rShock=%.1f 方块破坏=%s",
                ev.eventId, x, y, z, size, ev.rCore, ev.rIgnite, ev.rShock, destruction ? "允许" : "§c被安全模式禁止§a");
        sender.sendMessage(new TextComponentString(msg));
        TGCEAddon.getLogger().info("[核弹][命令] " + (player != null ? player.getName() : sender.getName()) + " " + msg.replace("§a", "").replace("§c", ""));
    }
}
