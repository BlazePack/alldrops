package com.blazepack.alldrops.gui.model

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.mixin.GuiGraphicsExtractorAccessor
import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.vertex.PoseStack
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.core.component.DataComponents
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.item.component.ResolvableProfile
import org.joml.Quaternionf
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Real 3D item models for the detail view, drawn the way Minecraft draws a dropped item: the
 * item's own model (vanilla, Hypixel's resource pack, or a player head with its skin) is
 * rendered into a small off-screen texture with a Y rotation, then placed in the GUI.
 *
 * Hypixel's custom models (`hypixel_skyblock:` ids) only exist while Hypixel's server resource
 * pack is loaded; for those and any other missing model, [stackFor] returns null and the
 * caller falls back to the flat icon spin.
 */
object Item3D {
    private val stacks = HashMap<String, ItemStack?>()
    private val modelExists = HashMap<String, Boolean>()

    fun register() {
        PictureInPictureRendererRegistry.register { _ -> SpinningItemRenderer() }
    }

    /** Forget cached lookups (call when the detail view opens: resource packs may have changed). */
    fun refresh() {
        stacks.clear()
        modelExists.clear()
    }

    /** An item stack that looks like the SkyBlock item, or null when its model isn't available. */
    fun stackFor(id: String): ItemStack? = stacks.getOrPut(id) {
        try {
            build(id)
        } catch (e: Exception) {
            AllDropsClient.LOGGER.debug("No 3D model for {}", id, e)
            null
        }
    }

    private fun build(id: String): ItemStack? {
        val meta = DropCatalog.meta(id) ?: return null
        val skull = meta.skull
        if (skull != null) {
            val stack = ItemStack(Items.PLAYER_HEAD)
            val props = PropertyMap(ImmutableMultimap.of("textures", Property("textures", skull)))
            val profile = GameProfile(UUID.nameUUIDFromBytes(skull.toByteArray(StandardCharsets.UTF_8)), "AllDrops", props)
            stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile))
            return stack
        }
        val model = meta.model?.let { Identifier.tryParse(it) } ?: return null
        if (!hasModel(model)) return null
        val stack = ItemStack(Items.PAPER)
        stack.set(DataComponents.ITEM_MODEL, model)
        meta.color?.let { stack.set(DataComponents.DYED_COLOR, DyedItemColor(it)) }
        if (meta.glint == true) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
        return stack
    }

    /** Item model definitions live at assets/<namespace>/items/<path>.json in 1.21.4+. */
    private fun hasModel(model: Identifier): Boolean = modelExists.getOrPut(model.toString()) {
        val file = Identifier.fromNamespaceAndPath(model.namespace, "items/${model.path}.json")
        Minecraft.getInstance().resourceManager.getResource(file).isPresent
    }

    /**
     * Queues [stack] centred on ([cx], [cy]), [size] GUI px tall, turned [angle] radians about
     * the vertical axis. @return false if it could not be queued (caller draws the flat icon).
     */
    fun draw(g: GuiGraphicsExtractor, stack: ItemStack, cx: Float, cy: Float, size: Float, angle: Float): Boolean {
        val mc = Minecraft.getInstance()
        val state = ItemStackRenderState()
        mc.itemModelResolver.updateForTopItem(state, stack, ItemDisplayContext.FIXED, mc.level, null, 0)
        if (state.isEmpty) return false
        // A little extra room: a turning item is wider than its front view at some angles.
        val half = (size * 0.75f).toInt().coerceAtLeast(8)
        val x = cx.toInt()
        val y = cy.toInt()
        val pip = SpinningItemState(state, angle, x - half, y - half, x + half, y + half, size, null)
        (g as GuiGraphicsExtractorAccessor).alldropsGuiRenderState().addPicturesInPictureState(pip)
        return true
    }
}

/** One frame of the spinning item: its prepared model, angle and where it goes on screen. */
class SpinningItemState(
    val item: ItemStackRenderState,
    val angle: Float,
    private val x0: Int,
    private val y0: Int,
    private val x1: Int,
    private val y1: Int,
    private val scale: Float,
    private val scissor: ScreenRectangle?,
) : PictureInPictureRenderState {
    override fun x0() = x0
    override fun y0() = y0
    override fun x1() = x1
    override fun y1() = y1
    override fun scale() = scale
    override fun scissorArea(): ScreenRectangle? = scissor
    override fun bounds(): ScreenRectangle? = PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissor)
}

class SpinningItemRenderer : PictureInPictureRenderer<SpinningItemState>() {
    override fun getRenderStateClass(): Class<SpinningItemState> = SpinningItemState::class.java

    override fun renderToTexture(state: SpinningItemState, pose: PoseStack, collector: SubmitNodeCollector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D)
        // GUI space has Y down; models have Y up (same flip vanilla uses for big GUI items).
        pose.scale(1f, -1f, -1f)
        pose.mulPose(Quaternionf().rotationX(0.12f).rotateY(state.angle))
        state.item.submit(pose, collector, 15728880, OverlayTexture.NO_OVERLAY, 0)
    }

    // The default origin is the bottom edge of the texture (made for entities standing on it), which
    // put the item's centre on the bottom edge and cut off its lower half. Items are centred.
    override fun getTranslateY(height: Int, guiScale: Int): Float = height / 2f

    override fun getTextureLabel(): String = "alldrops_spinning_item"
}
