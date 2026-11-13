package net.coderbot.iris.uniforms.custom.cached;

import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.parsing.VectorType;
import net.coderbot.iris.vendored.joml.Vector2f;
import net.coderbot.iris.gl.IrisRenderSystem;

import java.util.function.Supplier;

public class Float2VectorCachedUniform extends VectorCachedUniform<Vector2f> {

	public Float2VectorCachedUniform(String name, UniformUpdateFrequency updateFrequency, Supplier<Vector2f> supplier) {
		super(name, updateFrequency, new Vector2f(), supplier);
	}

	@Override
	protected void setFrom(Vector2f other) {
		this.cached.set(other);
	}

	@Override
	public void push(int location) {
		IrisRenderSystem.uniform2f(location, this.cached.x, this.cached.y);
	}

	@Override
	public VectorType getType() {
		return VectorType.VEC2;
	}
}
