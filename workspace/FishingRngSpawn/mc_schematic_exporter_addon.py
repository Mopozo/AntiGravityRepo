"""Installable Blender 4.x / 5.x Add-on: MC Schematic Exporter (.schem + .litematic).

Install in Blender:
  Edit -> Preferences -> Add-ons -> Install from Disk -> select this file.
Panel location:
  3D Viewport -> Sidebar (N key) -> MC Schematic tab.
"""
from __future__ import annotations

import os
import sys

import bpy
from bpy.props import BoolProperty, IntVectorProperty, StringProperty

bl_info = {
    "name": "MC Schematic Exporter (.schem & .litematic)",
    "author": "FishingRngSpawn Tools",
    "version": (1, 0, 0),
    "blender": (4, 0, 0),
    "location": "View3D > Sidebar > MC Schematic",
    "description": "Export voxel & custom Blender scenes directly to WorldEdit .schem (v2) and Litematica .litematic (v6).",
    "category": "Import-Export",
}


class MCSCHEM_Properties(bpy.types.PropertyGroup):
    output_prefix: StringProperty(
        name="Output Prefix",
        description="Destination file path without extension (e.g. //fishing_rng_spawn)",
        default="//fishing_rng_spawn",
        subtype="FILE_PATH",
    )
    export_schem: BoolProperty(
        name="Export .schem (WorldEdit / FAWE)",
        default=True,
    )
    export_litematic: BoolProperty(
        name="Export .litematic (Litematica)",
        default=True,
    )
    selected_only: BoolProperty(
        name="Selected Objects Only",
        default=False,
    )
    spawn_offset: IntVectorProperty(
        name="Spawn Offset (MC X,Y,Z)",
        description="WEOffset anchor used by WorldEdit //paste",
        default=(0, 16, 0),
        size=3,
    )


class MCSCHEM_OT_export(bpy.types.Operator):
    bl_idname = "mc_schematic.export"
    bl_label = "Export MC Schematic"
    bl_description = "Export scene to Sponge .schem (v2) and/or Litematica .litematic (v6)"

    def execute(self, context):
        props = context.scene.mc_schem_props
        # Ensure exporter helper module can be imported from adjacent folder
        for cand in (
            os.path.dirname(os.path.abspath(__file__)),
            os.path.dirname(bpy.data.filepath) if bpy.data.filepath else "",
            os.path.dirname(os.path.dirname(bpy.data.filepath)) if bpy.data.filepath else "",
        ):
            if cand and cand not in sys.path and os.path.isfile(os.path.join(cand, "blender_export_schematic.py")):
                sys.path.insert(0, cand)
        try:
            from blender_export_schematic import export_scene_to_schematics
        except ImportError as exc:
            self.report({"ERROR"}, f"Missing blender_export_schematic.py beside add-on/.blend: {exc}")
            return {"CANCELLED"}

        out_path = bpy.path.abspath(props.output_prefix)
        res = export_scene_to_schematics(
            out_prefix=out_path,
            export_schem=props.export_schem,
            export_litematic=props.export_litematic,
            spawn_offset=tuple(props.spawn_offset),
            selected_only=props.selected_only,
        )
        self.report(
            {"INFO"},
            f"Exported {res['total_blocks']:,} blocks (lossless={res['lossless_objects']}, voxelized={res['voxelized_objects']})",
        )
        return {"FINISHED"}


class MCSCHEM_PT_panel(bpy.types.Panel):
    bl_label = "MC Schematic"
    bl_idname = "MCSCHEM_PT_panel"
    bl_space_type = "VIEW_3D"
    bl_region_type = "UI"
    bl_category = "MC Schematic"

    def draw(self, context):
        layout = self.layout
        props = context.scene.mc_schem_props
        layout.prop(props, "output_prefix")
        layout.prop(props, "export_schem")
        layout.prop(props, "export_litematic")
        layout.prop(props, "selected_only")
        layout.prop(props, "spawn_offset")
        layout.separator()
        layout.operator("mc_schematic.export", icon="EXPORT")


_CLASSES = (MCSCHEM_Properties, MCSCHEM_OT_export, MCSCHEM_PT_panel)


def register():
    for cls in _CLASSES:
        bpy.utils.register_class(cls)
    bpy.types.Scene.mc_schem_props = bpy.props.PointerProperty(type=MCSCHEM_Properties)


def unregister():
    del bpy.types.Scene.mc_schem_props
    for cls in reversed(_CLASSES):
        bpy.utils.unregister_class(cls)


if __name__ == "__main__":
    register()
