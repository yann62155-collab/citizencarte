package fr.citizen.carte.mc;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Registre {
    private Registre() { }

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CitizenCarte.MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CitizenCarte.MODID);
    public static final DeferredRegister<CreativeModeTab> ONGLETS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CitizenCarte.MODID);

    public static final DeferredItem<LivreItem> LIVRE = ITEMS.register("livre_collection",
            () -> new LivreItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final DeferredItem<BoosterItem> BOOSTER = ITEMS.register("booster_citizen",
            () -> new BoosterItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    public static final DeferredBlock<PresentoirBlock> PRESENTOIR = BLOCKS.register("presentoir",
            () -> new PresentoirBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 6.0F).sound(SoundType.WOOD)));

    public static final DeferredItem<BlockItem> PRESENTOIR_ITEM = ITEMS.register("presentoir",
            () -> new BlockItem(PRESENTOIR.get(), new Item.Properties()));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ONGLET = ONGLETS.register("cartes",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.citizencarte"))
                    .icon(() -> new ItemStack(LIVRE.get()))
                    .displayItems((params, sortie) -> {
                        sortie.accept(LIVRE.get());
                        sortie.accept(BOOSTER.get());
                        sortie.accept(PRESENTOIR_ITEM.get());
                    })
                    .build());

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ONGLETS.register(bus);
    }
}
