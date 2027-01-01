package com.joplayx.client.config;

import com.joplayx.client.VillagerRerollClient;
import com.joplayx.client.util.*;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** A modal search panel within the existing merchant screen: the live trade menu stays open. */
public final class MerchantSearchPanel extends Screen {
    private record Choice(String name,ItemStack icon,RerollerConfig.EnchantTarget target) {}
    private final MerchantScreen merchant;
    private final Villager villager;
    private final Workstation station;
    private final Map<AbstractWidget,Boolean> previousVisibility=new IdentityHashMap<>();
    private final List<AbstractWidget> attached=new ArrayList<>();
    private List<QuickSetup.Candidate> candidates=List.of();
    private List<Choice> choices=List.of(),visible=List.of();
    private int selectedStation=-1,page;
    private boolean open;
    private String query="",message="";
    private Choice selected;
    private EditBox search,quantity,price,secondPrice;
    private Runnable pending;
    private Button toggle, tierMinus, tierPlus, tierAny;
    private boolean tierAnyOn;
    public MerchantSearchPanel(MerchantScreen merchant,Villager villager,Workstation station){
        super(Text.tr("merchant.title"));this.merchant=merchant;this.villager=villager;this.station=station;
    }
    public MerchantScreen merchant(){return merchant;}
    public boolean open(){return open;}
    public void attach(int w,int h){
        toggle=Button.builder(Text.tr("merchant.open"),b->pending=this::show).bounds(Math.max(4,(w-276)/2),Math.max(2,(h-166)/2-22),110,20).build();
        Screens.getWidgets(merchant).add(toggle);
    }
    public void resizePanel(int w,int h){
        var oldPos=selectedStation>=0&&selectedStation<candidates.size()?candidates.get(selectedStation).pos():null;
        String oldQuantity=quantity==null?null:quantity.getValue(),oldPrice=price==null?null:price.getValue(),oldSecond=secondPrice==null?null:secondPrice.getValue();
        attached.clear();previousVisibility.clear();attach(w,h);
        if(open){open=false;show();
            if(oldPos!=null)for(int i=0;i<candidates.size();i++)if(candidates.get(i).pos().equals(oldPos))selectedStation=i;
            if(selected!=null){if(oldQuantity!=null)quantity.setValue(oldQuantity);if(oldPrice!=null)price.setValue(oldPrice);if(oldSecond!=null&&secondPrice!=null)secondPrice.setValue(oldSecond);}
        }
    }
    public void show(){
        if(minecraft.player==null || minecraft.player.containerMenu!=merchant.getMenu())return;
        VillagerRerollClient.CONTROLLER.pauseForConfig(minecraft);
        candidates=QuickSetup.candidates(minecraft,villager);
        selectedStation=candidates.size()==1?0:-1;
        if(selectedStation==0 && !locked()) QuickSetup.confirm(minecraft,villager,candidates.getFirst());
        for(var widget:Screens.getWidgets(merchant)){previousVisibility.put(widget,widget.isVisible());widget.setVisible(false);}
        open=true;init(merchant.width,merchant.height);
        if(selected==null)setFocused(search);
        merchant.setFocused(getFocused());
    }
    public void hide(){
        Screens.getWidgets(merchant).removeAll(attached);attached.clear();
        previousVisibility.forEach((w,v)->w.setVisible(v));previousVisibility.clear();
        merchant.setFocused(null);open=false;
    }
    @Override public void onClose(){hide();}
    @Override public boolean isPauseScreen(){return false;}
    private boolean locked(){return merchant.getMenu().getTraderXp()>0 || villager.getVillagerData().level()!=1;}
    @Override protected void init(){
        Screens.getWidgets(merchant).removeAll(attached);attached.clear();
        int inner=width-32;
        // Only useful with a choice to make. A single workstation is selected already.
        button("merchant.station",width-134,30,118,()->{
            candidates=QuickSetup.candidates(minecraft,villager);
            selectedStation=candidates.isEmpty()?-1:(selectedStation+1)%candidates.size();
            if(selectedStation>=0)QuickSetup.preview(villager,candidates.get(selectedStation).pos());
        }).setVisible(candidates.size()!=1);
        if(selected==null){
            choices=station==Workstation.LECTERN?TradeCatalog.enchantments().stream().map(id->new Choice(SearchNames.name(id,true),SearchNames.item("minecraft:enchanted_book"),new RerollerConfig.EnchantTarget(id,EnchantmentTiers.defaultTier(id),64))).toList()
                :TradeCatalog.forStation(station).stream().map(e->new Choice(e.label(),SearchNames.item(e.item()),e.target())).toList();
            search=addRenderableWidget(new EditBox(font,16,72,inner,20,Text.tr("picker.search")));
            search.setMaxLength(128);search.setValue(query);search.setHint(Text.tr("picker.search"));
            search.setResponder(s->{query=s;page=0;pending=this::refreshRows;});
            refreshRows();setFocused(search);merchant.setFocused(search);
        }else{
            var target=selected.target();
            boolean book=target.kind==SearchTarget.Kind.ENCHANTMENT;
            var range=book?EnchantmentTiers.lookup(target.enchantmentId):null;
            boolean single=range!=null&&range.single();
            tierAnyOn=book&&!single&&target.minLevel<=0;
            int boxW=(inner-8)/2;
            String tierText=book&&(tierAnyOn||target.minLevel<=0)&&!single?"":String.valueOf(book?target.minLevel:target.minQuantity);
            if(book&&!single){
                tierMinus=button("tier.minus",16,104,20,()->stepTier(-1));
                tierPlus=button("tier.plus",16+boxW-20,104,20,()->stepTier(1));
                quantity=field(38,104,Math.max(24,boxW-44),tierText);
                tierAny=button(tierAnyOn?"tier.any_on":"tier.any",16,128,72,this::toggleAny);
            }else quantity=field(16,104,boxW,single?String.valueOf(range.min()):tierText);
            if(book){
                quantity.setMaxLength(3);
                quantity.setHint(Text.tr("tier.any_hint"));
                quantity.setEditable(!single&&!tierAnyOn);
                quantity.setResponder(this::onTierTyped);
            }
            price=field(20+inner/2,104,(inner-8)/2,String.valueOf(target.maxEmeraldCost));
            if(!target.secondPaymentItemId.isEmpty())secondPrice=field(16,142,inner,String.valueOf(target.maxSecondPayment));else secondPrice=null;
            button("merchant.add",16,height-54,(inner-8)/2,()->save(false));
            button("merchant.start",20+inner/2,height-54,(inner-8)/2,()->save(true)).active=!locked();
            button("picker.previous",16,height-28,(inner-8)/2,()->{selected=null;message="";rebuildWidgets();});
            button("merchant.back",20+inner/2,height-28,(inner-8)/2,this::hide);
        }
        syncWidgets();
    }
    private EditBox field(int x,int y,int w,String value){var box=addRenderableWidget(new EditBox(font,x,y,w,20,Component.empty()));box.setMaxLength(4);box.setValue(value);return box;}
    private final List<Button> rows=new ArrayList<>();
    private Button previous,next,back;
    private void refreshRows(){
        rows.forEach(this::removeWidget);rows.clear();
        if(previous!=null){removeWidget(previous);removeWidget(next);removeWidget(back);}
        var q=query.trim().toLowerCase(Locale.ROOT);
        visible=choices.stream().filter(c->c.name().toLowerCase(Locale.ROOT).contains(q)||c.target().targetId().contains(q)||c.target().paymentItemId.contains(q)).toList();
        int count=Math.max(1,(height-132)/22),start=page*count;
        if(start>=visible.size()&&page>0){page=0;start=0;}
        for(int i=start;i<Math.min(visible.size(),start+count);i++){
            var choice=visible.get(i);
            rows.add(addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(choice.name(),width-68)),b->pending=()->{selected=choice;message="";rebuildWidgets();}).bounds(36,98+(i-start)*22,width-52,20).build()));
        }
        previous=button("picker.previous",16,height-28,65,()->{page--;refreshRows();});previous.active=page>0;previous.setVisible(visible.size()>count);
        next=button("picker.next",85,height-28,65,()->{page++;refreshRows();});next.active=start+count<visible.size();next.setVisible(visible.size()>count);
        back=button("merchant.back",154,height-28,width-170,this::hide);
        syncWidgets();
    }
    private void syncWidgets(){
        Screens.getWidgets(merchant).removeAll(attached);attached.clear();
        for(var child:children())if(child instanceof AbstractWidget widget)attached.add(widget);
        Screens.getWidgets(merchant).addAll(attached);
    }
    private Button button(String key,int x,int y,int w,Runnable action){return addRenderableWidget(Button.builder(Text.tr(key),b->pending=action).bounds(x,y,w,20).build());}
    private void stepTier(int delta){
        var range=EnchantmentTiers.lookup(selected.target().enchantmentId);
        if(range==null||range.single())return;
        int next=EnchantmentTiers.step(range,parseLoose(quantity.getValue()),delta);
        tierAnyOn=next<=0;
        quantity.setEditable(next>0);
        quantity.setValue(next<=0?"":Integer.toString(next));
        if(tierAny!=null)tierAny.setMessage(Text.tr(tierAnyOn?"tier.any_on":"tier.any"));
    }
    private void toggleAny(){
        var range=EnchantmentTiers.lookup(selected.target().enchantmentId);
        if(range==null||range.single())return;
        boolean on=tierAnyOn||"0".equals(quantity.getValue().trim());
        tierAnyOn=!on;
        if(tierAnyOn){quantity.setValue("");quantity.setEditable(false);}
        else{quantity.setEditable(true);quantity.setValue(Integer.toString(range.max()));}
        if(tierAny!=null)tierAny.setMessage(Text.tr(tierAnyOn?"tier.any_on":"tier.any"));
    }
    private void onTierTyped(String value){
        String digits=value.chars().filter(Character::isDigit).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString();
        if(!digits.equals(value)){quantity.setValue(digits);return;}
        if(!value.isBlank()&&!value.equals("0"))tierAnyOn=false;
    }
    private static int parseLoose(String text){try{return text==null||text.isBlank()?0:Integer.parseInt(text.trim());}catch(NumberFormatException e){return 0;}}
    private void save(boolean start){
        try{
            var draft=selected.target();
            boolean book=draft.kind==SearchTarget.Kind.ENCHANTMENT;
            String raw=quantity.getValue().trim();
            int amount=book&&(tierAnyOn||raw.isEmpty()||raw.equals("0"))?0:Integer.parseInt(raw);
            int cost=Integer.parseInt(price.getValue());
            int second=secondPrice==null?64:Integer.parseInt(secondPrice.getValue());
            if(cost<1||cost>9999||second<1||second>9999)throw new NumberFormatException();
            var target=WishlistStore.criteria(draft);
            if(book){
                var range=EnchantmentTiers.lookup(target.enchantmentId);
                if(!tierAnyOn&&!raw.isEmpty()&&!raw.equals("0")&&(amount<0||amount>255))throw new NumberFormatException();
                target.minLevel=EnchantmentTiers.clamp(range,amount);
            }else{
                if(amount<1||amount>9999)throw new NumberFormatException();
                target.minQuantity=amount;
            }
            target.maxEmeraldCost=cost;target.maxSecondPayment=second;target.workstation=station.id;
            if(start){
                if(locked()){message=Text.str("merchant.locked");return;}
                if(selectedStation<0 || selectedStation>=candidates.size() || !QuickSetup.confirm(minecraft,villager,candidates.get(selectedStation))){message=Text.str("merchant.choose_station");return;}
            }
            RerollerConfig.get().targets.add(target);RerollerConfig.save();
            if(start){hide();VillagerRerollClient.CONTROLLER.resume(minecraft);}
            else{selected=null;message=Text.str("merchant.added");rebuildWidgets();}
        }catch(NumberFormatException e){message=Text.str("merchant.numbers");}
    }
    @Override public void tick(){
        if(pending!=null){var action=pending;pending=null;action.run();}
        if(!open)return;
        if(minecraft.player==null || minecraft.level==null || minecraft.player.containerMenu!=merchant.getMenu() || !villager.isAlive()){hide();return;}
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) { int mx=g.mouseX(),my=g.mouseY(); float dt=g.partialTicks();
        Ui.frame(g,font,title,8,8,width-16,height-12);
        String position=selectedStation<0?Text.str("merchant.unset"):candidates.get(selectedStation).pos().toShortString();
        Ui.text(g,font,station.block.getName().getString()+" · "+position,16,34,width-156,Ui.TEXT);
        String status=locked()?Text.str("merchant.locked"):message.isEmpty()?Text.str(candidates.isEmpty()?"merchant.missing":candidates.size()>1?"merchant.ambiguous":"merchant.novice"):message;
        Ui.text(g,font,status,16,56,width-32,locked()?Ui.RED:message.isEmpty()&&candidates.size()==1?Ui.MUTED:Ui.GOLD);
        if(selected==null){
            int count=Math.max(1,(height-132)/22),start=page*count;
            for(int i=start;i<Math.min(visible.size(),start+count);i++)g.item(visible.get(i).icon(),17,100+(i-start)*22);
            if(visible.isEmpty())g.text(font,Text.tr("picker.empty"),16,101,0xFFFFFFFF);
        }else{
            g.item(selected.icon(),16,72);g.text(font,font.plainSubstrByWidth(selected.name(),width-58),38,76,0xFFFFFFFF);
            boolean book=selected.target().kind==SearchTarget.Kind.ENCHANTMENT;
            g.text(font,Text.tr(book?"editbox.tier":"search.quantity"),16,94,0xFFFFFFFF);
            if(book){
                var range=EnchantmentTiers.lookup(selected.target().enchantmentId);
                String hint=range==null?"":range.single()?Text.str("tier.single"):Text.str("tier.range",range.min(),range.max());
                if(!hint.isEmpty())g.text(font,font.plainSubstrByWidth(hint,width-100),96,134,0xFFBBBBBB);
            }
            g.text(font,Text.tr("search.max_price"),20+(width-32)/2,94,0xFFFFFFFF);
            if(secondPrice!=null)g.text(font,Text.tr("search.second_max"),16,132,0xFFFFFFFF);
            String payment=SearchNames.name(selected.target().paymentItemId,false);
            if(selected.target().kind==SearchTarget.Kind.ENCHANTMENT)payment=SearchNames.name("minecraft:emerald",false);
            g.text(font,font.plainSubstrByWidth(Text.str("merchant.payment",payment),width-32),16,height-68,0xFFBBBBBB);
        }
        for(var child:children())if(child instanceof AbstractWidget widget&&widget.isVisible())widget.extractRenderState(g);
    }
}
