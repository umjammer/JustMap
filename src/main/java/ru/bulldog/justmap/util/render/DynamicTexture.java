package ru.bulldog.justmap.util.render;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/**
 * CPU-side image backed by a GPU texture.
 * <p>
 * 26.4 removed {@code net.minecraft.client.renderer.texture.DynamicTexture}
 * (and the whole {@code AbstractTexture} hierarchy); textures are now
 * {@link TextureHandle}s produced by {@code TextureProvider}s. This class
 * restores the old "image + upload()" workflow on top of
 * {@link TextureResources}, the same way vanilla's {@code MapTextureManager} does.
 */
public class DynamicTexture implements TextureHandle, AutoCloseable {

	private static final Set<Identifier> REGISTERED = ConcurrentHashMap.newKeySet();

	private NativeImage pixels;
	private final TextureResources resources;

	/** Wraps {@code image} (taking ownership) and uploads it immediately. */
	public DynamicTexture(Supplier<String> label, NativeImage image) {
		this.pixels = image;
		this.resources = TextureResources.from2dImage(label != null ? label : () -> "justmap-dynamic", image);
	}

	public DynamicTexture(Supplier<String> label, int width, int height, boolean clear) {
		this(label, new NativeImage(width, height, clear));
	}

	public NativeImage getPixels() {
		return this.pixels;
	}

	public void upload() {
		if (this.pixels == null || this.resources.texture().isClosed()) return;
		this.pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), this.resources.texture());
	}

	@Override
	public GpuTextureView textureView() {
		return this.resources.textureView();
	}

	@Override
	public GpuSampler sampler() {
		return this.resources.sampler();
	}

	/**
	 * Makes this texture reachable through the {@code TextureManager} under {@code id},
	 * replacing whatever was registered there before. The previous texture is not
	 * closed ({@link ExternalTextureProvider} never releases): its owner must do that.
	 */
	public DynamicTexture register(Identifier id) {
		Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(this.resources));
		REGISTERED.add(id);
		return this;
	}

	/**
	 * {@code TextureManager.getTexture} never returns null any more (unknown ids fall
	 * back to loading a resource), so "already registered?" has to be tracked here.
	 */
	public static boolean isRegistered(Identifier id) {
		return REGISTERED.contains(id);
	}

	@Override
	public void close() {
		if (this.pixels != null) {
			this.pixels.close();
			this.pixels = null;
		}
		this.resources.close();
	}
}
