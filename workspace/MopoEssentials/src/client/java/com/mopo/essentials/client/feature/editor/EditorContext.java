package com.mopo.essentials.client.feature.editor;

import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Consumer;

public interface EditorContext {
	ItemStack getWorkingStack();

	void mutateStack(Consumer<ItemStack> mutator, boolean recordUndo);

	void replaceStack(ItemStack newStack, boolean recordUndo);

	HolderLookup.Provider registries();

	void showStatus(String message, boolean error);

	void switchTab(EditorTab tab);

	void openRgbStudioFor(String initialText, int loreIndexTarget);

	void rebuildActiveTab();

	int getRgbLoreTarget();

	void setRgbLoreTarget(int loreIndex);

	String getRgbDraftText();

	void setRgbDraftText(String text);

	ItemStack getArmorPiece(EquipmentSlot slot);

	void setArmorPiece(EquipmentSlot slot, ItemStack stack);

	void loadEquippedArmorSet();

	void openArmorPieceInEditor(EquipmentSlot slot);

	void openHeadEditorFor(EquipmentSlot sourceSlot, ItemStack headStack, HeadDatabaseService.HeadEntry entry);

	int applyGradientToArmor(GradientEngine.GradientOptions options, boolean notifyStatus);

	boolean isTextInputFocused();

	void focusWidget(AbstractWidget widget);

	void openVault();

	void openVaultInsert(List<ItemStack> items, String label);
}
