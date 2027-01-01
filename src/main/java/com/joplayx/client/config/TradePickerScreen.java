package com.joplayx.client.config;

import com.joplayx.client.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import java.util.*;

public class TradePickerScreen extends Screen {
    private record Choice(String label,ItemStack icon,RerollerConfig.EnchantTarget target) {}
    private final Screen parent;
    private final boolean books;
    private List<Choice> choices=List.of(),visible=List.of();
    private EditBox search;
    private String query="";
    private int page;
    private Runnable pending;
    public TradePickerScreen(Screen parent,boolean books){super(Text.tr(books?"picker.books":"picker.trades"));this.parent=parent;this.books=books;}
    @Override protected void init() {
        var station=Workstation.from(RerollerConfig.get().workstation);
        choices=books?TradeCatalog.enchantments().stream().map(id->new Choice(SearchNames.name(id,true),
                SearchNames.item("minecraft:enchanted_book"),new RerollerConfig.EnchantTarget(id,EnchantmentTiers.defaultTier(id),64))).toList()
                :TradeCatalog.forStation(station).stream().filter(e->!e.item().equals("minecraft:enchanted_book"))
                .map(e->new Choice(e.label(),SearchNames.item(e.item()),e.target())).toList();
        // Librarians sell books and items; every other profession only has the item list.
        if(station==Workstation.LECTERN){
            tab("picker.tab_books",true,width-8-2*62-2);tab("picker.tab_items",false,width-8-62);
        }
        search=addRenderableWidget(new EditBox(font,8,42,width-16,20,Text.tr("picker.search")));
        search.setMaxLength(128);search.setValue(query);
        search.setHint(Text.tr("picker.search"));
        search.setResponder(s->{query=s;page=0;pending=this::refresh;});
        refresh();
    }
    private void tab(String key,boolean forBooks,int x){
        addRenderableWidget(Button.builder(Text.tr(key),b->pending=()->minecraft.gui.setScreen(new TradePickerScreen(parent,forBooks)))
                .bounds(x,21,62,18).build()).active=books!=forBooks;
    }
    private int perPage(){return Math.max(1,(height-124)/22);}
    private List<Button> rows=new ArrayList<>();
    private Button previous,next,custom,done;
    private void refresh() {
        rows.forEach(this::removeWidget);rows.clear();
        if(previous!=null){removeWidget(previous);removeWidget(next);removeWidget(custom);removeWidget(done);}
        String q=query.toLowerCase(Locale.ROOT).trim();
        visible=choices.stream().filter(c->c.label().toLowerCase(Locale.ROOT).contains(q)||c.target().targetId().contains(q)
                ||c.target().paymentItemId.contains(q)).toList();
        int count=perPage(),from=page*count;
        if(from>=visible.size()&&page>0){page=0;from=0;}
        for(int i=from;i<Math.min(visible.size(),from+count);i++) {
            var c=visible.get(i);String label=font.plainSubstrByWidth(c.label(),width-66);
            rows.add(addRenderableWidget(Button.builder(Component.literal(label),b->pending=()->
                    minecraft.gui.setScreen(new TargetEditScreen(parent,c.target()))).bounds(30,66+(i-from)*22,width-38,20).build()));
        }
        previous=button("picker.previous",8,height-50,70,()->{page--;refresh();});previous.active=page>0;previous.setVisible(visible.size()>count);
        next=button("picker.next",width-78,height-50,70,()->{page++;refresh();});next.active=from+count<visible.size();next.setVisible(visible.size()>count);
        custom=button("picker.custom",8,height-26,(width-20)/2,()->{
            var t=new RerollerConfig.EnchantTarget("",1,64);t.kind=books?SearchTarget.Kind.ENCHANTMENT:SearchTarget.Kind.ITEM;
            minecraft.gui.setScreen(new TargetEditScreen(parent,t));
        });
        done=button("button.cancel",12+(width-20)/2,height-26,(width-20)/2,this::onClose);
    }
    private Button button(String key,int x,int y,int w,Runnable action){return addRenderableWidget(Button.builder(Text.tr(key),b->pending=action).bounds(x,y,w,20).build());}
    @Override public void tick(){if(pending!=null){var r=pending;pending=null;r.run();}}
    @Override public void onClose(){minecraft.gui.setScreen(parent);}
    @Override public void extractRenderState(GuiGraphicsExtractor g) { int mx=g.mouseX(),my=g.mouseY(); float dt=g.partialTicks();
        Ui.frame(g,font,title,width,height);super.extractRenderState(g);
        int count=perPage(),from=page*count;
        for(int i=from;i<Math.min(visible.size(),from+count);i++)g.item(visible.get(i).icon(),9,68+(i-from)*22);
        if(visible.isEmpty())g.text(font,Text.tr("picker.empty"),8,72,Ui.MUTED);
        if(visible.size()>count)g.centeredText(font,(page+1)+" / "+((visible.size()+count-1)/count),width/2,height-44,Ui.TEXT);
        Ui.text(g,font,Text.str("picker.note"),8,26,width-16-(RerollerConfig.get().workstation.equals("lectern")?132:0),Ui.MUTED);
    }
}
