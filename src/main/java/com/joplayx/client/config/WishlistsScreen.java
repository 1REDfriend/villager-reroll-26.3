package com.joplayx.client.config;

import com.joplayx.client.util.Text;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

public class WishlistsScreen extends Screen {
    private final Screen parent;
    private EditBox name;
    private Button add;
    private String draft="",message="";
    private int selected=-1,page;
    private Runnable pending;
    private List<WishlistStore.Wishlist> all;
    public WishlistsScreen(Screen parent){super(Text.tr("wishlists.title"));this.parent=parent;}
    @Override protected void init(){
        all=new ArrayList<>(WishlistStore.starters());all.addAll(RerollerConfig.get().wishlists);
        name=addRenderableWidget(new EditBox(font,8,24,width-16-94,20,Text.tr("wishlists.name")));
        name.setMaxLength(48);name.setValue(draft);name.setHint(Text.tr("wishlists.name"));name.setResponder(s->draft=s);
        int rows=Math.max(1,(height-122)/22),from=page*rows;
        for(int i=from;i<Math.min(all.size(),from+rows);i++){
            int index=i;var p=all.get(i);
            addRenderableWidget(Button.builder(Component.literal((selected==i?"✓ ":"")+Ui.fit(font,p.name,width-64)),b->pending=()->{
                selected=index;draft=p.name;rebuildWidgets();
            }).bounds(8,50+(i-from)*22,width-16,20).build());
        }
        int w=(width-24)/3;boolean chosen=selected>=0&&selected<all.size(),paged=all.size()>rows;
        button("wishlists.save",width-98,24,90,()->attempt(()->{
            if(RerollerConfig.get().wishlists.size()>=100)throw new IllegalArgumentException();
            var p=WishlistStore.capture(draft,RerollerConfig.get().workstation,RerollerConfig.get().targets);
            RerollerConfig.get().wishlists.add(p);RerollerConfig.save();message=Text.str("wishlists.saved");rebuildWidgets();
        }));
        button("wishlists.import",8,height-26,w,()->attempt(()->{
            if(RerollerConfig.get().wishlists.size()>=100)throw new IllegalArgumentException();
            var p=WishlistStore.parse(minecraft.keyboardHandler.getClipboard());
            RerollerConfig.get().wishlists.add(p);RerollerConfig.save();message=Text.str("wishlists.saved");rebuildWidgets();
        }));
        button("wishlists.export",12+w,height-50,w,()->attempt(()->{
            minecraft.keyboardHandler.setClipboard(WishlistStore.export(all.get(selected)));message=Text.str("wishlists.copied");
        })).setVisible(chosen);
        add=button("wishlists.add",8,height-50,w,()->attempt(()->{
            var cfg=RerollerConfig.get();var p=all.get(selected);
            if(cfg.targets.size()+p.targets.size()>100)throw new IllegalArgumentException();
            p.targets.forEach(t->cfg.targets.add(WishlistStore.criteria(t)));cfg.workstation=p.workstation;
            com.joplayx.client.util.QuickSetup.clear();cfg.clearLecternPos();RerollerConfig.save();minecraft.gui.setScreen(parent);
        }));
        add.setVisible(chosen);
        button("wishlists.duplicate",16+2*w,height-50,w,()->attempt(()->{
            if(RerollerConfig.get().wishlists.size()>=100)throw new IllegalArgumentException();
            var p=WishlistStore.parse(WishlistStore.export(all.get(selected)));
            p.name=(!draft.isBlank()&&!draft.equals(p.name))?draft:font.plainSubstrByWidth(p.name,140)+" (copy)";
            if(p.name.length()>48)p.name=p.name.substring(0,48);
            RerollerConfig.get().wishlists.add(p);RerollerConfig.save();message=Text.str("wishlists.saved");rebuildWidgets();
        })).setVisible(chosen);
        button("button.done",16+2*w,height-26,w,this::onClose);
        int half=(w-4)/2;
        var previous=button("picker.previous_short",12+w,height-26,half,()->{page--;rebuildWidgets();});previous.active=page>0;previous.setVisible(paged);
        var next=button("picker.next_short",16+w+half,height-26,half,()->{page++;rebuildWidgets();});next.active=from+rows<all.size();next.setVisible(paged);
    }
    private void attempt(Runnable r){try{r.run();}catch(IllegalArgumentException|IndexOutOfBoundsException e){message=Text.str("wishlists.invalid");}}
    private Button button(String key,int x,int y,int w,Runnable r){return addRenderableWidget(Button.builder(Text.tr(key),b->pending=r).bounds(x,y,w,20).build());}
    @Override public void tick(){if(pending!=null){var r=pending;pending=null;r.run();}}
    @Override public void onClose(){minecraft.gui.setScreen(parent);}
    @Override public void extractRenderState(GuiGraphicsExtractor g) { int mx=g.mouseX(),my=g.mouseY(); float dt=g.partialTicks();
        Ui.frame(g,font,title,width,height);super.extractRenderState(g);Ui.primary(g,add);
        Ui.text(g,font,message.isEmpty()?Text.str(selected<0?"wishlists.choose":"wishlists.note"):message,8,height-64,width-16,message.isEmpty()?Ui.MUTED:Ui.GOLD);
    }
}
