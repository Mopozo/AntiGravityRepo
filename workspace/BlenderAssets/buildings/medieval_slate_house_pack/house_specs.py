"""20 Unique Medieval Slate House Blueprints (9 One-Story + 11 Two-Story).

Every house shares the cohesive Aethelgard Medieval Slate aesthetic (stone masonry
base, dark-oak timber framing, cream calcite/sandstone plaster, concave swept
deepslate roofs with pale stone bargeboards & horns, shuttered windows, flower
boxes, corbelled chimneys) while varying footprint shape, story count, roof type,
porch/stoop/balcony/oriel/dormer/turret accents, and proportions.
"""
from __future__ import annotations

from typing import List

from house_engine import (
    ChimneySpec,
    DoorSpec,
    DormerSpec,
    HouseSpec,
    LeanToSpec,
    OrielSpec,
    PorchSpec,
    StairSpec,
    WingSpec,
)


def get_all_house_specs() -> List[HouseSpec]:
    return [
        # ===================================================================
        # GROUP A: 1-STORY COTTAGES & VILLAGE HOMES (01 - 09)
        # ===================================================================

        # 01: Cozy Hearth Cottage — Compact E-W rectangle, stone stoop, West chimney, front dormer
        HouseSpec(
            slug="01_cozy_hearth_cottage",
            title="Cozy Hearth Cottage",
            stories_label="1-story",
            shape_label="Compact Rectangle (E-W)",
            description="Compact 1-story stone-and-plaster cottage with swept deepslate roof, stone entry stoop, West hearth chimney, and centered front dormer.",
            seed=101,
            wings=[
                WingSpec(x0=-4, x1=4, z0=-3, z1=3, stories=1, ridge_axis="x", roof_style="swept", wall_style="half_plaster"),
            ],
            doors=[DoorSpec(x=0, z=3, out_dir="south", style="stoop")],
            dormers=[DormerSpec(wing_idx=0, center=0, side="south")],
            chimneys=[ChimneySpec(wx=-4, wz=0, out_dir="west")],
        ),

        # 02: Gable-Front Cottage — Narrow deep N-S street-facing gable, covered stoop, East chimney
        HouseSpec(
            slug="02_gable_front_cottage",
            title="Gable-Front Cottage",
            stories_label="1-story",
            shape_label="Narrow Deep Rectangle (N-S)",
            description="Narrow street-facing 1-story cottage with ornate front stone bargeboard gable, arched attic window, front stoop, and East stone chimney.",
            seed=102,
            wings=[
                WingSpec(x0=-3, x1=3, z0=-5, z1=5, stories=1, ridge_axis="z", roof_style="swept", wall_style="half_plaster"),
            ],
            doors=[DoorSpec(x=0, z=5, out_dir="south", style="stoop")],
            chimneys=[ChimneySpec(wx=3, wz=-1, out_dir="east")],
        ),

        # 03: Longhouse Cottage — Wide 4-bay longhouse, gabled portico, twin front dormers, rear chimney, East firewood rack
        HouseSpec(
            slug="03_longhouse_cottage",
            title="Twin-Dormer Longhouse",
            stories_label="1-story",
            shape_label="Wide Longhouse (E-W)",
            description="Wide 1-story medieval longhouse with projecting gabled front portico, twin symmetric roof dormers, rear stone chimney, and East firewood lean-to.",
            seed=103,
            wings=[
                WingSpec(x0=-7, x1=7, z0=-3, z1=3, stories=1, ridge_axis="x", roof_style="swept", wall_style="half_plaster"),
            ],
            doors=[DoorSpec(x=0, z=3, out_dir="south", style="portico")],
            dormers=[
                DormerSpec(wing_idx=0, center=-4, side="south"),
                DormerSpec(wing_idx=0, center=4, side="south"),
            ],
            chimneys=[ChimneySpec(wx=0, wz=-3, out_dir="north")],
            leantos=[LeanToSpec(x0=8, x1=9, z0=-2, z1=2, out_dir="east", style="firewood")],
        ),

        # 04: L-Wing Cottage — 1-story L-shaped cottage with covered SW nook porch & mitered L-roof
        HouseSpec(
            slug="04_l_wing_cottage",
            title="L-Wing Garden Cottage",
            stories_label="1-story",
            shape_label="L-Shaped (1-Story)",
            description="Charming 1-story L-shaped cottage featuring a mitered hall + cross-wing swept slate roof, covered SW corner porch, front dormer, and West chimney.",
            seed=104,
            wings=[
                WingSpec(x0=-6, x1=6, z0=-4, z1=2, stories=1, ridge_axis="x", roof_style="swept", wall_style="half_plaster", trim_ends=("west",)),
                WingSpec(x0=0, x1=6, z0=-4, z1=6, stories=1, ridge_axis="z", roof_style="swept", wall_style="half_plaster", trim_ends=("north", "south")),
            ],
            doors=[DoorSpec(x=-3, z=2, out_dir="south", style="porch_flush")],
            porches=[
                PorchSpec(x0=-7, x1=-1, z0=3, z1=6, stairs_side="south", stairs_span=(-4, -2), attach_sides=("north", "east"), has_roof=True, roof_slope_dir="south"),
            ],
            dormers=[DormerSpec(wing_idx=0, center=-3, side="south")],
            chimneys=[ChimneySpec(wx=-6, wz=-1, out_dir="west")],
        ),

        # 05: T-Gable Cottage — 1-story T-shaped triple-gable cottage, South gable entry, rear chimney
        HouseSpec(
            slug="05_t_gable_cottage",
            title="Triple-Gable T-Cottage",
            stories_label="1-story",
            shape_label="T-Shaped Triple-Gable",
            description="1-story T-shaped cottage with three stone-trimmed gables meeting in clean 45-degree mitered valleys, projecting South entry stoop, and rear chimney.",
            seed=105,
            wings=[
                WingSpec(x0=-6, x1=6, z0=-5, z1=1, stories=1, ridge_axis="x", roof_style="swept", wall_style="half_plaster", trim_ends=("west", "east")),
                WingSpec(x0=-3, x1=3, z0=-2, z1=5, stories=1, ridge_axis="z", roof_style="swept", wall_style="half_plaster", trim_ends=("south",)),
            ],
            doors=[DoorSpec(x=0, z=5, out_dir="south", style="stoop")],
            chimneys=[ChimneySpec(wx=0, wz=-5, out_dir="north")],
        ),

        # 06: Catslide Saltbox Cottage — Asymmetric sweeping rear catslide roof, front porch, West chimney
        HouseSpec(
            slug="06_catslide_saltbox_cottage",
            title="Catslide Saltbox Cottage",
            stories_label="1-story",
            shape_label="Asymmetric Saltbox / Catslide",
            description="Authentic medieval 1-story saltbox cottage with a steep front slate slope and a long sweeping rear catslide roof, covered front porch, front dormer, and West chimney.",
            seed=106,
            wings=[
                WingSpec(x0=-5, x1=5, z0=-5, z1=3, stories=1, ridge_axis="x", roof_style="saltbox", saltbox_ridge_z=0, wall_style="half_plaster", trim_ends=("west", "east")),
            ],
            doors=[DoorSpec(x=-2, z=3, out_dir="south", style="porch_flush")],
            porches=[
                PorchSpec(x0=-6, x1=1, z0=4, z1=6, stairs_side="south", stairs_span=(-3, -1), attach_sides=("north",), has_roof=True, roof_slope_dir="south"),
            ],
            dormers=[DormerSpec(wing_idx=0, center=2, side="south")],
            chimneys=[ChimneySpec(wx=-5, wz=0, out_dir="west")],
        ),

        # 07: Jerkinhead Clipped-Gable Cottage — Wide half-hipped roof, timber-heavy plaster walls, twin dormers
        HouseSpec(
            slug="07_jerkinhead_cottage",
            title="Clipped-Gable Jerkinhead Cottage",
            stories_label="1-story",
            shape_label="Half-Hipped Jerkinhead",
            description="Wide 1-story Tudor-style cottage topped with a clipped half-hipped (jerkinhead) swept slate roof, timber-framed plaster walls, front & rear dormers, and East chimney.",
            seed=107,
            wings=[
                WingSpec(x0=-6, x1=6, z0=-4, z1=4, stories=1, ridge_axis="x", roof_style="jerkinhead", wall_style="timber_cottage", trim_ends=("west", "east"), gable_windows=False),
            ],
            doors=[DoorSpec(x=0, z=4, out_dir="south", style="stoop")],
            dormers=[
                DormerSpec(wing_idx=0, center=0, side="south"),
                DormerSpec(wing_idx=0, center=0, side="north"),
            ],
            chimneys=[ChimneySpec(wx=6, wz=0, out_dir="east")],
        ),

        # 08: Mini Courtyard U-Cottage — 1-story U-shaped cottage with sheltered front entry court
        HouseSpec(
            slug="08_courtyard_cottage",
            title="Courtyard Alcove Cottage",
            stories_label="1-story",
            shape_label="U-Shaped Courtyard (1-Story)",
            description="Cozy 1-story U-shaped cottage whose twin projecting front gables frame a paved stone entry alcove, anchored by a rear stone hearth chimney.",
            seed=108,
            wings=[
                WingSpec(x0=-6, x1=6, z0=-5, z1=1, stories=1, ridge_axis="x", roof_style="swept", wall_style="half_plaster", trim_ends=("west", "east")),
                WingSpec(x0=-6, x1=-2, z0=-2, z1=5, stories=1, ridge_axis="z", roof_style="swept", wall_style="half_plaster", trim_ends=("south",), gable_windows=False),
                WingSpec(x0=2, x1=6, z0=-2, z1=5, stories=1, ridge_axis="z", roof_style="swept", wall_style="half_plaster", trim_ends=("south",), gable_windows=False),
            ],
            doors=[DoorSpec(x=0, z=1, out_dir="south", style="porch_flush")],
            chimneys=[ChimneySpec(wx=0, wz=-5, out_dir="north")],
            courtyard_floor=(-1, 1, 2, 5),
        ),

        # 09: Stone Crofter Cottage — Full rustic stone masonry walls + attached West slate lean-to shed
        HouseSpec(
            slug="09_stone_crofter_cottage",
            title="Stone Crofter & Shed",
            stories_label="1-story",
            shape_label="Stone Masonry + West Lean-To",
            description="Sturdy all-stone 1-story crofter's cottage with plaster gable peaks, projecting front portico, attached West slate-roofed workshop shed, front dormer, and East chimney.",
            seed=109,
            wings=[
                WingSpec(x0=-4, x1=6, z0=-4, z1=2, stories=1, ridge_axis="x", roof_style="swept", wall_style="stone_cottage"),
            ],
            doors=[DoorSpec(x=1, z=2, out_dir="south", style="portico")],
            dormers=[DormerSpec(wing_idx=0, center=1, side="south")],
            chimneys=[ChimneySpec(wx=6, wz=-1, out_dir="east")],
            leantos=[LeanToSpec(x0=-7, x1=-5, z0=-3, z1=1, out_dir="west", style="shed")],
        ),

        # ===================================================================
        # GROUP B: 2-STORY TOWNHOUSES, VILLAGE HOUSES & MANORS (10 - 20)
        # ===================================================================

        # 10: Narrow Townhouse — Compact tall 2-story street-facing townhouse (N-S ridge)
        HouseSpec(
            slug="10_narrow_townhouse",
            title="Narrow Street Townhouse",
            stories_label="2-story",
            shape_label="Tall Narrow Rectangle (N-S)",
            description="Compact tall 2-story medieval townhouse built for dense village lanes, with a steep street-facing stone-trimmed gable, entry stoop, rear chimney, and West-wall staircase.",
            seed=201,
            wings=[
                WingSpec(x0=-3, x1=3, z0=-5, z1=5, stories=2, ridge_axis="z", roof_style="swept"),
            ],
            doors=[DoorSpec(x=0, z=5, out_dir="south", style="stoop")],
            chimneys=[ChimneySpec(wx=0, wz=-5, out_dir="north")],
            stair=StairSpec(x0=-2, z0=1, dx=0, dz=-1, rail_side=(1, 0)),
        ),

        # 11: Oriel Townhouse — Wide street-facing 2-story townhouse with offset entry & cantilevered South Oriel Bay
        HouseSpec(
            slug="11_oriel_townhouse",
            title="Oriel Bay Townhouse",
            stories_label="2-story",
            shape_label="Wide Street Townhouse + Oriel",
            description="Street-facing 2-story merchant townhouse combining an offset SW stone entry stoop with a signature 2nd-floor cantilevered South Oriel Bay window and West chimney.",
            seed=202,
            wings=[
                WingSpec(x0=-5, x1=5, z0=-5, z1=5, stories=2, ridge_axis="z", roof_style="swept"),
            ],
            doors=[DoorSpec(x=-3, z=5, out_dir="south", style="stoop")],
            oriels=[OrielSpec(cx=2, cz=5, out_dir="south", width=3)],
            chimneys=[ChimneySpec(wx=-5, wz=-1, out_dir="west")],
            stair=StairSpec(x0=4, z0=-3, dx=0, dz=1, rail_side=(-1, 0)),
        ),

        # 12: Classic Hall House — Balanced 3-bay 2-story rectangular house with full-width covered front porch & twin dormers
        HouseSpec(
            slug="12_classic_hall_house",
            title="Full-Porch Hall House",
            stories_label="2-story",
            shape_label="Wide Hall + Full Front Porch",
            description="Balanced 2-story village hall house with a full-width covered timber front porch, connected railings, twin South dormers, rear dormer, and West tapered stone chimney.",
            seed=203,
            wings=[
                WingSpec(x0=-6, x1=6, z0=-3, z1=3, stories=2, ridge_axis="x", roof_style="swept"),
            ],
            doors=[DoorSpec(x=0, z=3, out_dir="south", style="porch_flush")],
            porches=[
                PorchSpec(x0=-7, x1=7, z0=4, z1=6, stairs_side="south", stairs_span=(-1, 1), attach_sides=("north",), has_roof=True, roof_slope_dir="south"),
            ],
            dormers=[
                DormerSpec(wing_idx=0, center=-3, side="south"),
                DormerSpec(wing_idx=0, center=3, side="south"),
                DormerSpec(wing_idx=0, center=0, side="north"),
            ],
            chimneys=[ChimneySpec(wx=-6, wz=0, out_dir="west")],
            stair=StairSpec(x0=-2, z0=-2, dx=1, dz=0, rail_side=(0, 1)),
        ),

        # 13: L-Shaped Village House — Standalone cousin of medieval_slate_house (L-nook porch, oriel, 3 dormers)
        HouseSpec(
            slug="13_l_shaped_village_house",
            title="Aethelgard L-Shaped House",
            stories_label="2-story",
            shape_label="L-Shaped (SE Wing + Oriel)",
            description="Standalone 2-story L-shaped village house featuring a Hall + Cross-Wing swept slate roof, covered SW nook porch, South cantilevered Oriel Bay, 3 dormers, and West chimney.",
            seed=204,
            wings=[
                WingSpec(x0=-7, x1=7, z0=-5, z1=1, stories=2, ridge_axis="x", roof_style="swept", trim_ends=("west",)),
                WingSpec(x0=1, x1=7, z0=-5, z1=5, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("north", "south")),
            ],
            doors=[DoorSpec(x=-4, z=1, out_dir="south", style="porch_flush")],
            porches=[
                PorchSpec(x0=-8, x1=-1, z0=2, z1=5, stairs_side="south", stairs_span=(-5, -3), attach_sides=("north", "east"), has_roof=True, roof_slope_dir="south"),
            ],
            oriels=[OrielSpec(cx=4, cz=5, out_dir="south", width=5)],
            dormers=[
                DormerSpec(wing_idx=0, center=-4, side="south"),
                DormerSpec(wing_idx=0, center=-4, side="north"),
                DormerSpec(wing_idx=1, center=0, side="east"),
            ],
            chimneys=[ChimneySpec(wx=-7, wz=-2, out_dir="west")],
            stair=StairSpec(x0=-2, z0=-4, dx=1, dz=0, rail_side=(0, 1)),
        ),

        # 14: Mirrored L-Balcony House — Reversed L-shape (SW wing + East hall) with 2nd-story covered corner balcony!
        HouseSpec(
            slug="14_mirrored_l_balcony_house",
            title="Corner-Balcony L-House",
            stories_label="2-story",
            shape_label="Mirrored L-Shape + 2F Balcony",
            description="Mirrored 2-story L-shaped house with a projecting SW gable wing, SE covered entry loggia crowned by a walkable 2nd-story timber corner balcony, rear dormer, and East chimney.",
            seed=205,
            wings=[
                WingSpec(x0=-7, x1=7, z0=-5, z1=1, stories=2, ridge_axis="x", roof_style="swept", trim_ends=("east",)),
                WingSpec(x0=-7, x1=-1, z0=-5, z1=5, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("north", "south")),
            ],
            doors=[DoorSpec(x=4, z=1, out_dir="south", style="porch_flush")],
            porches=[
                PorchSpec(
                    x0=1, x1=8, z0=2, z1=5,
                    stairs_side="south", stairs_span=(3, 5),
                    attach_sides=("north", "west"),
                    has_roof=True, roof_slope_dir="south",
                    upper_balcony=True,
                    balcony_door=(4, 1, "south"),
                ),
            ],
            dormers=[
                DormerSpec(wing_idx=0, center=4, side="north"),
                DormerSpec(wing_idx=1, center=0, side="west"),
            ],
            chimneys=[ChimneySpec(wx=7, wz=-2, out_dir="east")],
            stair=StairSpec(x0=2, z0=-4, dx=-1, dz=0, rail_side=(0, 1)),
        ),

        # 15: T-Shaped Merchant House — 2-story triple-gable T-shape with centered South Oriel crowning the entrance
        HouseSpec(
            slug="15_t_shaped_merchant_house",
            title="T-Gable Merchant House",
            stories_label="2-story",
            shape_label="T-Shaped Triple-Gable (2-Story)",
            description="Prominent 2-story T-shaped merchant house with three matching pale-stone gables, ground stone stoop crowned by a 2nd-story cantilevered South Oriel Bay, rear dormers, and North chimney.",
            seed=206,
            wings=[
                WingSpec(x0=-7, x1=7, z0=-5, z1=1, stories=2, ridge_axis="x", roof_style="swept", trim_ends=("west", "east")),
                WingSpec(x0=-3, x1=3, z0=-2, z1=5, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("south",)),
            ],
            doors=[DoorSpec(x=0, z=5, out_dir="south", style="stoop")],
            oriels=[OrielSpec(cx=0, cz=5, out_dir="south", width=3)],
            dormers=[
                DormerSpec(wing_idx=0, center=-4, side="north"),
                DormerSpec(wing_idx=0, center=4, side="north"),
            ],
            chimneys=[ChimneySpec(wx=0, wz=-5, out_dir="north")],
            stair=StairSpec(x0=-6, z0=-4, dx=1, dz=0, rail_side=(0, 1)),
        ),

        # 16: Split-Level Wing House — 2-story main block + seamlessly joined lower 1-story slate side wing!
        HouseSpec(
            slug="16_split_level_wing_house",
            title="Split-Height Artisan House",
            stories_label="2+1-story",
            shape_label="Split-Level (2F Main + 1F Wing)",
            description="Asymmetric split-height village house pairing a tall 2-story N-S main dwelling and gabled portico with a lower 1-story East workshop wing, dormer, and West chimney.",
            seed=207,
            wings=[
                WingSpec(x0=-6, x1=2, z0=-4, z1=4, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("north", "south")),
                WingSpec(x0=2, x1=8, z0=-3, z1=3, stories=1, ridge_axis="x", roof_style="swept", wall_style="half_plaster", trim_ends=("east",)),
            ],
            doors=[
                DoorSpec(x=-2, z=4, out_dir="south", style="portico"),
                DoorSpec(x=5, z=3, out_dir="south", style="stoop"),
            ],
            dormers=[DormerSpec(wing_idx=1, center=5, side="south")],
            chimneys=[ChimneySpec(wx=-6, wz=0, out_dir="west")],
            stair=StairSpec(x0=-5, z0=-3, dx=1, dz=0, rail_side=(0, 1)),
        ),

        # 17: Corner Turret House — 2-story hall house with attached tall square concave-spire corner turret!
        HouseSpec(
            slug="17_corner_turret_house",
            title="Spire-Turret Townhouse",
            stories_label="2-story",
            shape_label="Hall + Square Spire Turret",
            description="Storybook 2-story medieval house anchored by a square SW stone-and-timber corner turret crowned with a steep concave deepslate spire, covered entry porch, front dormer, and East chimney.",
            seed=208,
            wings=[
                WingSpec(x0=-6, x1=6, z0=-4, z1=2, stories=2, ridge_axis="x", roof_style="swept", trim_ends=("west", "east")),
                WingSpec(x0=-6, x1=-2, z0=0, z1=4, stories=2, ridge_axis="spire", roof_style="spire", trim_ends=(), extra_height=3),
            ],
            doors=[DoorSpec(x=2, z=2, out_dir="south", style="porch_flush")],
            porches=[
                PorchSpec(x0=-1, x1=7, z0=3, z1=5, stairs_side="south", stairs_span=(1, 3), attach_sides=("north", "west"), has_roof=True, roof_slope_dir="south"),
            ],
            dormers=[DormerSpec(wing_idx=0, center=2, side="south")],
            chimneys=[ChimneySpec(wx=6, wz=-1, out_dir="east")],
            stair=StairSpec(x0=-2, z0=-3, dx=1, dz=0, rail_side=(0, 1)),
        ),

        # 18: Gambrel Guild House — 2-story steep double-pitched gambrel/bell slate roof with side dormers
        HouseSpec(
            slug="18_gambrel_guild_house",
            title="Gambrel Guild House",
            stories_label="2-story",
            shape_label="Double-Pitched Gambrel (N-S)",
            description="2-story medieval guild/inn-style house featuring a broad double-angled gambrel swept slate roof, recessed front portico, East & West roof dormers, and rear stone chimney.",
            seed=209,
            wings=[
                WingSpec(x0=-5, x1=5, z0=-4, z1=4, stories=2, ridge_axis="z", roof_style="gambrel"),
            ],
            doors=[DoorSpec(x=0, z=4, out_dir="south", style="portico")],
            dormers=[
                DormerSpec(wing_idx=0, center=0, side="east"),
                DormerSpec(wing_idx=0, center=0, side="west"),
            ],
            chimneys=[ChimneySpec(wx=0, wz=-4, out_dir="north")],
            stair=StairSpec(x0=-4, z0=-2, dx=0, dz=1, rail_side=(1, 0)),
        ),

        # 19: U-Courtyard Manor — 2-story U-shaped courtyard house with twin front gables & paved entry court
        HouseSpec(
            slug="19_u_courtyard_manor",
            title="Twin-Gable Courtyard Manor",
            stories_label="2-story",
            shape_label="U-Shaped Courtyard (2-Story)",
            description="Grand 2-story U-shaped village manor with two projecting front gable wings framing a paved stone courtyard, central recessed doorway, front & rear dormers, and North chimney.",
            seed=210,
            wings=[
                WingSpec(x0=-8, x1=8, z0=-5, z1=1, stories=2, ridge_axis="x", roof_style="swept", trim_ends=()),
                WingSpec(x0=-8, x1=-2, z0=-5, z1=5, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("north", "south")),
                WingSpec(x0=2, x1=8, z0=-5, z1=5, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("north", "south")),
            ],
            doors=[DoorSpec(x=0, z=1, out_dir="south", style="porch_flush")],
            dormers=[
                DormerSpec(wing_idx=0, center=0, side="south"),
                DormerSpec(wing_idx=0, center=0, side="north"),
            ],
            chimneys=[ChimneySpec(wx=-8, wz=-2, out_dir="west")],
            stair=StairSpec(x0=3, z0=-4, dx=1, dz=0, rail_side=(0, 1)),
            courtyard_floor=(-1, 1, 2, 5),
        ),

        # 20: Cruciform Elder House — 2-story 4-gable cross-shaped landmark house with East Oriel Bay & West chimney
        HouseSpec(
            slug="20_cruciform_elder_house",
            title="Cruciform Elder's Manor",
            stories_label="2-story",
            shape_label="Cruciform 4-Gable (+ Cross)",
            description="Landmark 2-story cruciform medieval house with four matching stone-trimmed gables meeting in crisp cross-valleys, South entry stoop, cantilevered East Oriel Bay, and West chimney.",
            seed=211,
            wings=[
                WingSpec(x0=-7, x1=7, z0=-3, z1=3, stories=2, ridge_axis="x", roof_style="swept", trim_ends=("west", "east")),
                WingSpec(x0=-3, x1=3, z0=-7, z1=7, stories=2, ridge_axis="z", roof_style="swept", trim_ends=("north", "south")),
            ],
            doors=[DoorSpec(x=0, z=7, out_dir="south", style="stoop")],
            oriels=[OrielSpec(cx=7, cz=0, out_dir="east", width=3)],
            chimneys=[ChimneySpec(wx=-7, wz=0, out_dir="west")],
            stair=StairSpec(x0=-2, z0=-6, dx=1, dz=0, rail_side=(0, 1)),
        ),
    ]
