package net.coderbot.iris.vertices;

import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;

public class IrisVertexFormats {
    public static final VertexFormatElement ENTITY_ELEMENT;
    public static final VertexFormatElement MID_TEXTURE_ELEMENT;
    public static final VertexFormatElement TANGENT_ELEMENT;
    public static final VertexFormatElement MID_BLOCK_ELEMENT;

    public static final VertexFormat TERRAIN;
    public static final VertexFormat ENTITY;

    private static final VertexFormatElement ELEMENT_POSITION = new VertexFormatElement(0, VertexFormatElement.EnumType.FLOAT, VertexFormatElement.EnumUsage.POSITION, 3);
    private static final VertexFormatElement ELEMENT_COLOR = new VertexFormatElement(0, VertexFormatElement.EnumType.UBYTE, VertexFormatElement.EnumUsage.COLOR, 4);
    private static final VertexFormatElement ELEMENT_UV0 = new VertexFormatElement(0, VertexFormatElement.EnumType.FLOAT, VertexFormatElement.EnumUsage.UV, 2);
    private static final VertexFormatElement ELEMENT_UV1 = new VertexFormatElement(1, VertexFormatElement.EnumType.SHORT, VertexFormatElement.EnumUsage.UV, 2);
    private static final VertexFormatElement ELEMENT_UV2 = new VertexFormatElement(2, VertexFormatElement.EnumType.SHORT, VertexFormatElement.EnumUsage.UV, 2);
    private static final VertexFormatElement ELEMENT_NORMAL = new VertexFormatElement(0, VertexFormatElement.EnumType.BYTE, VertexFormatElement.EnumUsage.NORMAL, 3);
    private static final VertexFormatElement ELEMENT_PADDING = new VertexFormatElement(0, VertexFormatElement.EnumType.BYTE, VertexFormatElement.EnumUsage.PADDING, 1);

    static {
        // 1.12.2: VertexFormatElement forces any element with index != 0 and usage != UV to UV usage
        // ("Multiple vertex elements of the same type other than UVs are not supported"). GENERIC
        // elements must use index 0; the attribute location is assigned by the port's
        // ChunkMeshAttribute ordinal, never by this index.
        ENTITY_ELEMENT = new VertexFormatElement(0, VertexFormatElement.EnumType.SHORT, VertexFormatElement.EnumUsage.GENERIC, 2);
        MID_TEXTURE_ELEMENT = new VertexFormatElement(0, VertexFormatElement.EnumType.FLOAT, VertexFormatElement.EnumUsage.GENERIC, 2);
        TANGENT_ELEMENT = new VertexFormatElement(0, VertexFormatElement.EnumType.BYTE, VertexFormatElement.EnumUsage.GENERIC, 4);
        MID_BLOCK_ELEMENT = new VertexFormatElement(0, VertexFormatElement.EnumType.BYTE, VertexFormatElement.EnumUsage.GENERIC, 3);

        TERRAIN = new VertexFormat();
        TERRAIN.addElement(ELEMENT_POSITION);
        TERRAIN.addElement(ELEMENT_COLOR);
        TERRAIN.addElement(ELEMENT_UV0);
        // UV1 (lightmap) — vanilla 1.12 VertexFormat.addElement() requires UV indices to be added
        // contiguously (uvOffsetsById.add(index, ...)), so UV2 may not follow UV0 directly.
        TERRAIN.addElement(ELEMENT_UV1);
        TERRAIN.addElement(ELEMENT_NORMAL);
        TERRAIN.addElement(ELEMENT_PADDING);
        TERRAIN.addElement(ENTITY_ELEMENT);
        TERRAIN.addElement(MID_TEXTURE_ELEMENT);
        TERRAIN.addElement(TANGENT_ELEMENT);
        TERRAIN.addElement(MID_BLOCK_ELEMENT);
        TERRAIN.addElement(ELEMENT_PADDING);

        ENTITY = new VertexFormat();
        ENTITY.addElement(ELEMENT_POSITION);
        ENTITY.addElement(ELEMENT_COLOR);
        ENTITY.addElement(ELEMENT_UV0);
        ENTITY.addElement(ELEMENT_UV1);
        ENTITY.addElement(ELEMENT_UV2);
        ENTITY.addElement(ELEMENT_NORMAL);
        ENTITY.addElement(ELEMENT_PADDING);
        ENTITY.addElement(MID_TEXTURE_ELEMENT);
        ENTITY.addElement(TANGENT_ELEMENT);
    }
}
