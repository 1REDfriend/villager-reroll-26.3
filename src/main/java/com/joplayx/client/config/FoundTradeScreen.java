package com.joplayx.client.config;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.*;
import java.util.*;

public class FoundTradeScreen extends Screen {
    private final Screen parent;
    private int page;
    private Button keep;
    private Runnable pending;
    private List<RerollerConfig.EnchantTarget> results;
    public FoundTradeScreen(Screen parent){super(Text.tr("results.title"));this.parent=parent;}
    @Override protected void init(){
        results=RerollerConfig.get().targets.stream().filter(t->t.bestPrice>=0).toList();page=Math.max(0,Math.min(page,results.size()-1));
        int w=(width-20)/2;
        boolean several=results.size()>1;
        keep=button("results.keep",8,height-76,w,()->action(SearchTarget.Status.ACQUIRED));keep.active=!results.isEmpty()&&results.get(page).status!=SearchTarget.Status.ACQUIRED;
        button("search.continue",12+w,height-76,w,()->action(SearchTarget.Status.ACTIVE)).active=!results.isEmpty()&&!results.get(page).active();
        var previous=button("picker.previous",width-160,22,74,()->{page--;rebuildWidgets();});previous.active=page>0;previous.setVisible(several);
        var next=button("picker.next",width-82,22,74,()->{page++;rebuildWidgets();});next.active=page+1<results.size();next.setVisible(several);
        button("results.next_villager",8,height-52,width-16,()->{
            VillagerRerollClient.CONTROLLER.pauseForConfig(minecraft);QuickSetup.clear();RerollerConfig.get().clearLecternPos();RerollerConfig.save();
            minecraft.gui.setScreen(null);
            if(minecraft.player!=null)minecraft.player.sendSystemMessage(Text.tr("results.aim_next",com.joplayx.client.input.Shortcuts.label(com.joplayx.client.input.Shortcut.SELECT_VILLAGER)));
        }).active=RerollerConfig.get().targets.stream().noneMatch(t->t.status==SearchTarget.Status.FOUND);
        button("button.done",8,height-28,width-16,this::onClose);
    }
    private void action(SearchTarget.Status status){results.get(page).status=status;RerollerConfig.save();rebuildWidgets();}
    private Button button(String key,int x,int y,int w,Runnable r){return addRenderableWidget(Button.builder(Text.tr(key),b->pending=r).bounds(x,y,w,20).build());}
    @Override public void tick(){if(pending!=null){var r=pending;pending=null;r.run();}}
    @Override public void onClose(){minecraft.gui.setScreen(parent);}
    @Override public void extractRenderState(GuiGraphicsExtractor g) { int mx=g.mouseX(),my=g.mouseY(); float dt=g.partialTicks();
        Ui.frame(g,font,title,width,height);super.extractRenderState(g);Ui.primary(g,keep);
        if(results.isEmpty())g.text(font,Text.tr("results.empty"),8,30,Ui.MUTED);
        if(results.size()>1){String at=(page+1)+" / "+results.size();g.text(font,at,width-10-font.width(at),6,Ui.MUTED);}
        if(!results.isEmpty()){
            var t=results.get(page);var icon=t.kind==SearchTarget.Kind.ENCHANTMENT?SearchNames.item("minecraft:enchanted_book"):SearchNames.item(t.itemId);
            g.item(icon,8,26);Ui.text(g,font,SearchNames.found(t),30,30,width-40-(results.size()>1?160:0),Ui.TEXT);
            var lines=List.of(t.kind==SearchTarget.Kind.ENCHANTMENT?Text.str("results.quantity",t.bestQuantity,t.bestLevel):Text.str("results.item_quantity",t.bestQuantity),
                Text.str("results.price",t.bestPrice,SearchNames.name(t.kind==SearchTarget.Kind.ENCHANTMENT?"minecraft:emerald":t.paymentItemId,false))
                    +(t.bestSecondPrice>0?" + "+t.bestSecondPrice+" "+SearchNames.name(t.kind==SearchTarget.Kind.ENCHANTMENT?"minecraft:book":t.secondPaymentItemId,false):""),
                t.previousBestPrice<0?Text.str("results.first"):Text.str("results.previous",t.previousBestPrice,t.previousBestQuantity),
                Text.str("search.status."+t.status.name().toLowerCase(Locale.ROOT)));
            for(int i=0;i<lines.size();i++)Ui.text(g,font,lines.get(i),8,50+i*13,width-16,i==lines.size()-1?EnchantTargetListScreen.statusColor(t.status):0xFFDDDDDD);
        }
        g.text(font,font.plainSubstrByWidth(Text.str("results.lock_note"),width-16),8,height-104,0xFFFFCC66);
        g.text(font,font.plainSubstrByWidth(Text.str("results.action_note"),width-16),8,height-90,0xFFBBBBBB);
    }
}
