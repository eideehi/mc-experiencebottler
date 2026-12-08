package net.eidee.minecraft.experiencebottler.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.eidee.minecraft.experiencebottler.block.Blocks;
import net.eidee.minecraft.experiencebottler.block.ExperienceKegBlock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;
import org.joml.Vector3f;

@Environment(EnvType.CLIENT)
public final class ExperienceKegOutline {
  private static final RenderStateDataKey<Direction> FACING = RenderStateDataKey.create();
  private static final List<Edge> EDGES = createEdges();

  private ExperienceKegOutline() {}

  public static void register() {
    LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register(
        (context, hit) -> {
          BlockOutlineRenderState outline = context.levelState().blockOutlineRenderState;
          if (outline != null) {
            BlockState state = context.level().getBlockState(outline.pos());
            if (state.is(Blocks.EXPERIENCE_KEG)) {
              outline.setData(FACING, state.getValue(ExperienceKegBlock.FACING));
            }
          }
        });
    LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register(ExperienceKegOutline::draw);
  }

  private static boolean draw(LevelRenderContext context, BlockOutlineRenderState outline) {
    Direction facing = outline == null ? null : outline.getData(FACING);
    if (facing == null || SharedConstants.DEBUG_SHAPES) {
      return true;
    }

    PoseStack poses = context.poseStack();
    Vec3 camera = context.levelState().cameraRenderState.pos;
    BlockPos pos = outline.pos();
    poses.pushPose();
    poses.translate(
        pos.getX() - camera.x + 0.5, pos.getY() - camera.y, pos.getZ() - camera.z + 0.5);
    poses.rotateDegrees(Axis.YP, 180 - facing.toYRot());
    poses.scale(1 / 16f, 1 / 16f, 1 / 16f);
    poses.translate(-8, 0, -8);

    SubmitNodeCollector collector = context.submitNodeCollector();
    float width = context.gameRenderer().gameRenderState().windowRenderState.appropriateLineWidth;
    if (outline.highContrast()) {
      // Vanilla draws the high-contrast line over a wider black border.
      submit(collector, poses, RenderTypes.secondaryBlockOutline(), 0xFF000000, 7);
      submit(collector, poses, RenderTypes.linesDepthBias(), 0xFF57FFE1, width);
    } else {
      RenderType lines =
          context.gameRenderer().useImprovedTransparency()
              ? RenderTypes.linesTranslucentNoDepthWrite()
              : RenderTypes.linesTranslucent();
      submit(collector, poses, lines, ARGB.black(102), width);
    }
    poses.popPose();
    return false;
  }

  private static void submit(
      SubmitNodeCollector collector, PoseStack poses, RenderType type, int color, float width) {
    collector.submitCustomGeometry(
        poses, type, (pose, buffer) -> {
          for (Edge edge : EDGES) {
            buffer.addVertex(pose, edge.from)
                .setColor(color).setNormal(pose, edge.direction).setLineWidth(width);
            buffer.addVertex(pose, edge.to)
                .setColor(color).setNormal(pose, edge.direction).setLineWidth(width);
          }
        });
  }

  // Edges of the north-facing experience_keg.json in its 0–16 model coordinates.
  private static List<Edge> createEdges() {
    List<Edge> edges = new ArrayList<>();
    addOctagon(edges, 6.55f, 0, 2);
    addOctagon(edges, 7.125f, 2, 12.5f);

    // Both walls of the carrying rim and the two openings through it.
    addOctagon(edges, 6.55f, 12.5f, 16);
    addOctagon(edges, 5.3125f, 12.5f, 16);
    addBox(edges, 6.0625f, 13.125f, 1.45f, 9.9375f, 15.125f, 2.6875f);
    addBox(edges, 6.0625f, 13.125f, 13.3125f, 9.9375f, 15.125f, 14.55f);

    float flangeRadius = (float) (1.875 * Math.sqrt(2));
    addPrism(
        edges, 12.5f, 12.9375f,
        new Vector2f(8, 8 - flangeRadius), new Vector2f(8 + flangeRadius, 8),
        new Vector2f(8, 8 + flangeRadius),
        new Vector2f(8 - flangeRadius, 8));
    addBox(edges, 6.8125f, 12.9375f, 6.8125f, 9.1875f, 14.0625f, 9.1875f);

    // The spout projects from the north face in two steps.
    addBox(edges, 6.6875f, 5.25f, 0.6875f, 9.3125f, 7.5f, 0.875f);
    addBox(edges, 7.1875f, 5.5625f, 0.125f, 8.8125f, 7.1875f, 0.6875f);
    return List.copyOf(edges);
  }

  private static void addOctagon(List<Edge> edges, float apothem, float bottom, float top) {
    double radius = apothem / Math.cos(Math.PI / 8);
    Vector2f[] corners = new Vector2f[8];
    for (int i = 0; i < corners.length; i++) {
      double angle = (i + 0.5) * Math.PI / 4;
      corners[i] =
          new Vector2f((float) (8 + radius * Math.cos(angle)), (float) (8 + radius * Math.sin(angle)));
    }
    addPrism(edges, bottom, top, corners);
  }

  private static void addBox(
      List<Edge> edges, float x0, float y0, float z0, float x1, float y1, float z1) {
    addPrism(
        edges, y0, y1, new Vector2f(x0, z0), new Vector2f(x1, z0),
        new Vector2f(x1, z1), new Vector2f(x0, z1));
  }

  private static void addPrism(List<Edge> edges, float bottom, float top, Vector2f... corners) {
    for (int i = 0; i < corners.length; i++) {
      Vector2f a = corners[i];
      Vector2f b = corners[(i + 1) % corners.length];
      Vector3f lower = new Vector3f(a.x, bottom, a.y);
      Vector3f upper = new Vector3f(a.x, top, a.y);
      edges.add(new Edge(lower, new Vector3f(b.x, bottom, b.y)));
      edges.add(new Edge(upper, new Vector3f(b.x, top, b.y)));
      edges.add(new Edge(lower, upper));
    }
  }

  private record Edge(Vector3f from, Vector3f to, Vector3f direction) {
    Edge(Vector3f from, Vector3f to) {
      this(from, to, new Vector3f(to).sub(from).normalize());
    }
  }
}
