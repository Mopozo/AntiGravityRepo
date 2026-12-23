package mopo.mopoDungeons;

import mopo.mopoDungeons.structure.StructureNbtParser;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class StructureNbtParserTest {

    @Test
    void parsesMc26LowercasePaletteSchema() throws IOException {
        byte[] nbt = buildSyntheticStructure("id", "properties");
        StructureNbtParser.ParsedRawStructure parsed = StructureNbtParser.parse(nbt);

        assertEquals(5, parsed.size().getBlockX());
        assertEquals(7, parsed.size().getBlockY());
        assertEquals(5, parsed.size().getBlockZ());

        assertEquals(1, parsed.jigsaws().size());
        assertEquals(BlockFace.SOUTH, parsed.jigsaws().getFirst().face());
        assertEquals("mopodungeons:door", parsed.jigsaws().getFirst().name());

        assertEquals(1, parsed.dataBlocks().size());
        assertEquals("mob:crypt_zombie", parsed.dataBlocks().getFirst().metadata());

        assertEquals(1, parsed.containers().size());
        assertEquals(Material.CHEST, parsed.containers().getFirst().material());
    }

    @Test
    void parsesLegacyCapitalizedPaletteSchema() throws IOException {
        byte[] nbt = buildSyntheticStructure("Name", "Properties");
        StructureNbtParser.ParsedRawStructure parsed = StructureNbtParser.parse(nbt);

        assertEquals(1, parsed.jigsaws().size());
        assertEquals("mopodungeons:door", parsed.jigsaws().getFirst().name());
        assertEquals(1, parsed.dataBlocks().size());
        assertEquals(1, parsed.containers().size());
    }

    private byte[] buildSyntheticStructure(String idKey, String propsKey) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(new GZIPOutputStream(baos))) {
            // Root compound ""
            dos.writeByte(10); dos.writeUTF("");

            // size: [5, 7, 5]
            dos.writeByte(9); dos.writeUTF("size"); dos.writeByte(3); dos.writeInt(3);
            dos.writeInt(5); dos.writeInt(7); dos.writeInt(5);

            // palette: 0=jigsaw, 1=structure_block, 2=chest
            dos.writeByte(9); dos.writeUTF("palette"); dos.writeByte(10); dos.writeInt(3);

            // palette[0] = jigsaw
            dos.writeByte(8); dos.writeUTF(idKey); dos.writeUTF("minecraft:jigsaw");
            dos.writeByte(10); dos.writeUTF(propsKey);
            dos.writeByte(8); dos.writeUTF("orientation"); dos.writeUTF("south_up");
            dos.writeByte(0);
            dos.writeByte(0);

            // palette[1] = structure_block
            dos.writeByte(8); dos.writeUTF(idKey); dos.writeUTF("minecraft:structure_block");
            dos.writeByte(0);

            // palette[2] = chest
            dos.writeByte(8); dos.writeUTF(idKey); dos.writeUTF("minecraft:chest");
            dos.writeByte(0);

            // blocks: 3 blocks
            dos.writeByte(9); dos.writeUTF("blocks"); dos.writeByte(10); dos.writeInt(3);

            // block 0: jigsaw at [2, 3, 4]
            writePos(dos, 2, 3, 4);
            dos.writeByte(3); dos.writeUTF("state"); dos.writeInt(0);
            dos.writeByte(10); dos.writeUTF("nbt");
            dos.writeByte(8); dos.writeUTF("name"); dos.writeUTF("mopodungeons:door");
            dos.writeByte(8); dos.writeUTF("target"); dos.writeUTF("mopodungeons:door");
            dos.writeByte(8); dos.writeUTF("final_state"); dos.writeUTF("minecraft:air");
            dos.writeByte(0);
            dos.writeByte(0);

            // block 1: data structure block at [2, 1, 2]
            writePos(dos, 2, 1, 2);
            dos.writeByte(3); dos.writeUTF("state"); dos.writeInt(1);
            dos.writeByte(10); dos.writeUTF("nbt");
            dos.writeByte(8); dos.writeUTF("mode"); dos.writeUTF("DATA");
            dos.writeByte(8); dos.writeUTF("metadata"); dos.writeUTF("mob:crypt_zombie");
            dos.writeByte(0);
            dos.writeByte(0);

            // block 2: chest at [1, 1, 1]
            writePos(dos, 1, 1, 1);
            dos.writeByte(3); dos.writeUTF("state"); dos.writeInt(2);
            dos.writeByte(0);

            // end root
            dos.writeByte(0);
        }
        return baos.toByteArray();
    }

    private void writePos(DataOutputStream dos, int x, int y, int z) throws IOException {
        dos.writeByte(9); dos.writeUTF("pos"); dos.writeByte(3); dos.writeInt(3);
        dos.writeInt(x); dos.writeInt(y); dos.writeInt(z);
    }
}
