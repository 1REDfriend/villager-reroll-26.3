package com.joplayx.client.config;

import com.joplayx.client.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import java.util.*;

/** Text responders only update suggestion data. They never mutate the screen's widget collection. */
public class TargetEditScreen extends Screen {
    private final Screen parent;
    private final RerollerConfig.EnchantTarget target;
    private EditBox id, level, price, payment, second, secondPrice;
    private Button tierMinus, tierPlus, tierAny, done;
    private String tierHint = "";
    private boolean tierAnyOn;
    private String lastTierId = "";
    private final List<Label> labels = new ArrayList<>();
    private List<String> ids = List.of(), suggestions = List.of();
    private EditBox suggestionOwner;
    private int dropdownX, dropdownY, dropdownW;
    private String error = "";
    private Runnable pending;
    private boolean initialized;
    private record Label(String key, int x, int y) {}
    public static final List<String> VANILLA_ENCHANTMENTS = List.of(
        "aqua_affinity", "bane_of_arthropods", "binding_curse", "blast_protection", "breach",
        "channeling", "density", "depth_strider", "efficiency", "feather_falling", "fire_aspect",
        "fire_protection", "flame", "fortune", "frost_walker", "impaling", "infinity", "knockback",
        "looting", "loyalty", "luck_of_the_sea", "lure", "lunge", "mending", "multishot", "piercing",
        "power", "projectile_protection", "protection", "punch", "quick_charge", "respiration",
        "riptide", "sharpness", "silk_touch", "smite", "soul_speed", "sweeping_edge", "swift_sneak",
        "thorns", "unbreaking", "vanishing_curse", "wind_burst");
    public TargetEditScreen(Screen parent, RerollerConfig.EnchantTarget target) {
        super(Text.tr(target.kind == SearchTarget.Kind.ENCHANTMENT ? "button.add_enchantment" : "button.add_item"));
        this.parent=parent; this.target=target;
    }
    @Override protected void init() {
        // Preserve drafts through GUI resizes without committing partial text to the config.
        boolean book=target.kind==SearchTarget.Kind.ENCHANTMENT;
        String oldId=initialized?id.getValue():target.targetId();
        if(!initialized){tierAnyOn=book&&target.minLevel<=0;lastTierId=target.enchantmentId==null?"":target.enchantmentId;}
        String oldLevel=initialized?level.getValue():book&&tierAnyOn?"":String.valueOf(book?target.minLevel:target.minQuantity);
        String oldPrice=initialized?price.getValue():String.valueOf(target.maxEmeraldCost);
        String oldPay=payment!=null?payment.getValue():target.paymentItemId;
        String oldSecond=second!=null?second.getValue():target.secondPaymentItemId;
        String oldSecondPrice=secondPrice!=null?secondPrice.getValue():String.valueOf(target.maxSecondPayment);
        labels.clear(); suggestions=List.of(); suggestionOwner=null;
        int col=(width-24)/2;
        id=field(book?"editbox.enchantment_id":"search.output",8,32,width-16,oldId);
        int tierBoxW=book?Math.max(24,col-44):col;
        level=field(book?"editbox.tier":"search.quantity",book?30:8,66,tierBoxW,oldLevel);
        if(book){
            labels.set(labels.size()-1,new Label("editbox.tier",8,56));
            level.setMaxLength(3);
            level.setHint(Text.tr("tier.any_hint"));
            level.setResponder(this::onTierTyped);
            tierMinus=stepper("tier.minus",8,()->stepTier(-1));
            tierPlus=stepper("tier.plus",8+col-20,()->stepTier(1));
            tierAny=addRenderableWidget(Button.builder(Text.tr("tier.any"),b->pending=this::toggleAny).bounds(8,90,64,20).build());
        }
        price=field("search.max_price",16+col,66,col,oldPrice);
        if(target.kind==SearchTarget.Kind.ITEM) {
            payment=field("search.payment",8,100,width-16,oldPay);
            second=field("search.second",8,134,col,oldSecond);
            secondPrice=field("search.second_max",16+col,134,col,oldSecondPrice);
        }
        ids=target.kind==SearchTarget.Kind.ITEM ? itemIds() : minecraft.level==null
                ? VANILLA_ENCHANTMENTS.stream().map(s->"minecraft:"+s).sorted().toList()
                : minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
                    .map(ref->ref.key().identifier().toString()).sorted().toList();
        id.setResponder(s->{suggest(id,s,ids);if(book)syncTier(false);});
        if(book)syncTier(false);
        if(payment!=null) payment.setResponder(s->suggest(payment,s,itemIds()));
        if(second!=null) second.setResponder(s->suggest(second,s,itemIds()));
        int bw=(width-24)/3;
        // Status actions only appear when they can do something: with a saved offer, or on an existing search.
        if(target.bestPrice>=0) {
            int sw=(width-28)/4;
            button("search.continue",8,height-52,sw,()->finish(SearchTarget.Status.ACTIVE,false));
            button("search.acquired",12+sw,height-52,sw,()->finish(SearchTarget.Status.ACQUIRED,false));
            button("search.ignore",16+2*sw,height-52,sw,()->finish(SearchTarget.Status.IGNORED,false));
            button("search.reset",20+3*sw,height-52,sw,()->finish(SearchTarget.Status.ACTIVE,true));
        } else if(RerollerConfig.get().targets.contains(target)) {
            if(target.active()) button("search.pause",8,height-52,bw,()->finish(SearchTarget.Status.IGNORED,false));
            else button("search.reactivate",8,height-52,bw,()->finish(SearchTarget.Status.ACTIVE,false));
        }
        done=button("button.done",8,height-26,2*bw+4,()->{if(save()) minecraft.gui.setScreen(parent);});
        button("button.cancel",16+2*bw,height-26,bw,()->minecraft.gui.setScreen(parent));
        initialized=true;
    }
    private List<String> itemIds() { return BuiltInRegistries.ITEM.keySet().stream().map(Object::toString).sorted().toList(); }
    private EditBox field(String label,int x,int y,int w,String value) {
        labels.add(new Label(label,x,y-10));
        var box=new EditBox(font,x,y,w,20,Text.tr(label));
        box.setMaxLength(256); box.setValue(value);
        return addRenderableWidget(box);
    }
    private Button button(String key,int x,int y,int w,Runnable action) {
        return addRenderableWidget(Button.builder(Text.tr(key),b->pending=action).bounds(x,y,w,20).build());
    }
    private Button stepper(String key,int x,Runnable action) {
        return addRenderableWidget(Button.builder(Text.tr(key),b->pending=action).bounds(x,66,20,20).build());
    }
    private EnchantmentTiers.Range currentRange() {
        if(ids==null||id==null) return null;
        String resolved=SearchNames.resolve(id.getValue(),ids,true);
        return ids.contains(resolved)?EnchantmentTiers.lookup(resolved):null;
    }
    private void syncTier(boolean force) {
        if(level==null) return;
        String resolved=SearchNames.resolve(id.getValue(),ids,true);
        if(!ids.contains(resolved)){tierHint="";layoutTier(true);updateSteppers();return;}
        var range=EnchantmentTiers.lookup(resolved);
        if(range!=null&&range.single()){
            layoutTier(false);
            level.setValue(Integer.toString(range.min()));
            level.setEditable(false);
            tierAnyOn=false;
            tierHint=Text.str("tier.single");
            lastTierId=resolved;
            return;
        }
        layoutTier(true);
        if(force||!resolved.equals(lastTierId)){
            tierAnyOn=false;
            level.setEditable(true);
            level.setValue(Integer.toString(range==null?1:range.max()));
        } else level.setEditable(!tierAnyOn);
        lastTierId=resolved;
        tierHint=range==null?"":Text.str("tier.range",range.min(),range.max());
        updateSteppers();
    }
    private void layoutTier(boolean steppers) {
        if(level==null||tierMinus==null) return;
        int col=(width-24)/2;
        tierMinus.setVisible(steppers); tierPlus.setVisible(steppers); tierAny.setVisible(steppers);
        if(steppers){level.setX(30);level.setWidth(Math.max(24,col-44));tierPlus.setX(8+col-20);}
        else {level.setX(8);level.setWidth(col);}
    }
    private boolean effectiveAny() {
        var range=currentRange();
        if(range!=null&&range.single()) return false;
        String raw=level.getValue().trim();
        return tierAnyOn||raw.isEmpty()||raw.equals("0");
    }
    private void updateSteppers() {
        if(tierMinus==null||!tierMinus.isVisible()) return;
        var range=currentRange();
        int current=parseLoose(level.getValue());
        boolean any=tierAnyOn||level.getValue().isBlank()||"0".equals(level.getValue().trim());
        tierMinus.active=range!=null&&!any&&current>range.min();
        tierPlus.active=range!=null&&(any||current<range.max());
        tierAny.setMessage(Text.tr(tierAnyOn||"0".equals(level.getValue().trim())?"tier.any_on":"tier.any"));
        // An empty box is "any" on save, but it stays editable so a new number can be typed.
        level.setEditable(!tierAnyOn&&(range==null||!range.single()));
    }
    private void stepTier(int delta) {
        var range=currentRange();
        if(range==null||range.single()) return;
        int next=EnchantmentTiers.step(range,parseLoose(level.getValue()),delta);
        tierAnyOn=next<=0;
        level.setEditable(next>0);
        level.setValue(next<=0?"":Integer.toString(next));
        updateSteppers();
    }
    private void toggleAny() {
        var range=currentRange();
        if(range!=null&&range.single()) return;
        boolean on=tierAnyOn||"0".equals(level.getValue().trim());
        tierAnyOn=!on;
        if(tierAnyOn){level.setValue("");level.setEditable(false);}
        else {level.setEditable(true);level.setValue(Integer.toString(range==null?1:range.max()));}
        updateSteppers();
    }
    private int readTier() {
        var range=currentRange();
        if(range!=null&&range.single()) return range.min();
        if(effectiveAny()) return 0;
        return EnchantmentTiers.clamp(range,Integer.parseInt(level.getValue().trim()));
    }
    private void onTierTyped(String value) {
        String digits=value.chars().filter(Character::isDigit).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString();
        if(!digits.equals(value)){level.setValue(digits);return;}
        if(!value.isBlank()&&!value.equals("0"))tierAnyOn=false;
    }
    private static int parseLoose(String text) {
        try {return text==null||text.isBlank()?0:Integer.parseInt(text.trim());}
        catch(NumberFormatException e){return 0;}
    }
    private void finish(SearchTarget.Status status,boolean reset) {
        if(!save()) return;
        if(reset) target.reset(); else target.status=status;
        RerollerConfig.save(); minecraft.gui.setScreen(parent);
    }
    private boolean save() {
        var identifier=Identifier.tryParse(SearchNames.resolve(id.getValue(),ids,target.kind==SearchTarget.Kind.ENCHANTMENT));
        try {
            if(identifier==null || !ids.contains(identifier.toString())) throw new IllegalArgumentException();
            int lv=target.kind==SearchTarget.Kind.ENCHANTMENT?readTier():positive(level.getValue()), cost=positive(price.getValue());
            String pay=target.paymentItemId, sec=target.secondPaymentItemId;
            int secMax=target.maxSecondPayment;
            if(target.kind==SearchTarget.Kind.ITEM) {
                var payId=Identifier.tryParse(SearchNames.resolve(payment.getValue(),itemIds(),false));
                if(payId==null || !BuiltInRegistries.ITEM.containsKey(payId)) throw new IllegalArgumentException();
                pay=payId.toString(); sec=SearchNames.resolve(second.getValue(),itemIds(),false);
                if(!sec.isEmpty()) {
                    var secId=Identifier.tryParse(sec);
                    if(secId==null || !BuiltInRegistries.ITEM.containsKey(secId)) throw new IllegalArgumentException();
                    sec=secId.toString();
                }
                secMax=positive(secondPrice.getValue());
            }
            boolean changed=!identifier.toString().equals(target.targetId()) || cost!=target.maxEmeraldCost
                || lv!=(target.kind==SearchTarget.Kind.ITEM?target.minQuantity:target.minLevel)
                || !pay.equals(target.paymentItemId) || !sec.equals(target.secondPaymentItemId) || secMax!=target.maxSecondPayment;
            if(changed) target.reset();
            if(target.kind==SearchTarget.Kind.ITEM) {target.itemId=identifier.toString();target.minQuantity=lv;}
            else {target.enchantmentId=identifier.toString();target.minLevel=lv;}
            target.maxEmeraldCost=cost;target.paymentItemId=pay;target.secondPaymentItemId=sec;target.maxSecondPayment=secMax;
            if(!RerollerConfig.get().targets.contains(target)) RerollerConfig.get().targets.add(target);
            RerollerConfig.save(); return true;
        } catch(IllegalArgumentException e) {error=Text.str("search.invalid");return false;}
    }
    private static int positive(String text) {
        int n=Integer.parseInt(text.trim()); if(n<1 || n>9999) throw new IllegalArgumentException(); return n;
    }
    private void suggest(EditBox owner,String value,List<String> candidates) {
        suggestionOwner=owner;
        String q=value.trim().toLowerCase(Locale.ROOT);
        // Empty and partial namespace input is valid while typing; no parsing or widget mutation here.
        suggestions=q.isEmpty() || candidates.contains(q) ? List.of() : candidates.stream().filter(s->SearchNames.matches(s,q,owner==id&&target.kind==SearchTarget.Kind.ENCHANTMENT)).limit(5).toList();
    }
    private void layoutSuggestions() {
        if(suggestionOwner==null || !suggestionOwner.isFocused()) {suggestions=List.of();return;}
        dropdownX=suggestionOwner.getX();dropdownW=suggestionOwner.getWidth();
        int count=Math.min(suggestions.size(),Math.max(0,(height-96)/20));
        suggestions=suggestions.subList(0,count);
        dropdownY=suggestionOwner.getY()+22;
        if(dropdownY+count*20>height-70) dropdownY=Math.max(18,suggestionOwner.getY()-count*20-2);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        layoutSuggestions();
        int index=(int)((e.y()-dropdownY)/20);
        if(e.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && !suggestions.isEmpty()
                && e.x()>=dropdownX && e.x()<dropdownX+dropdownW && e.y()>=dropdownY
                && index>=0 && index<suggestions.size()) {
            String value=suggestions.get(index);
            if(suggestionOwner==id&&target.kind==SearchTarget.Kind.ENCHANTMENT)lastTierId="";
            suggestionOwner.setValue(value); suggestions=List.of();return true;
        }
        suggestions=List.of();
        return super.mouseClicked(e,doubleClick);
    }
    @Override public void tick() {
        if(pending!=null){var action=pending;pending=null;action.run();}
        if(target.kind==SearchTarget.Kind.ENCHANTMENT)updateSteppers();
    }
    @Override public void onClose() {minecraft.gui.setScreen(parent);}
    @Override public void extractRenderState(GuiGraphicsExtractor g) { int mx=g.mouseX(),my=g.mouseY(); float dt=g.partialTicks();
        Ui.frame(g,font,title,width,height);
        super.extractRenderState(g);
        Ui.primary(g,done);
        for(var label:labels)g.text(font,font.plainSubstrByWidth(Text.str(label.key()),(width-24)/2),label.x(),label.y(),Ui.MUTED);
        String result=target.bestPrice<0?"":Text.str("search.best",target.bestPrice,target.bestQuantity);
        if(target.kind==SearchTarget.Kind.ENCHANTMENT && target.bestPrice==1) result+=" | "+Text.str("search.lowest");
        if(!tierHint.isEmpty())g.text(font,font.plainSubstrByWidth(tierHint,width-80),76,96,0xFFAAAAAA);
        if(target.kind==SearchTarget.Kind.ENCHANTMENT && target.vanillaBaseMinimum>0) {
            String key=target.bestPrice<=target.vanillaBaseMinimum?"search.base_reached":"search.base_minimum";
            g.text(font,font.plainSubstrByWidth(Text.str(key,target.vanillaBaseMinimum),width-16),8,114,0xFF88DD88);
            g.text(font,font.plainSubstrByWidth(Text.str("search.base_note"),width-16),8,128,0xFFAAAAAA);
        }
        g.text(font,font.plainSubstrByWidth(error.isEmpty()?result:error,width-16),8,height-64,error.isEmpty()?Ui.GOLD:Ui.RED);
        layoutSuggestions();
        if(!suggestions.isEmpty()) {
            g.fill(dropdownX-1,dropdownY-1,dropdownX+dropdownW+1,dropdownY+suggestions.size()*20+1,0xFF222222);
            for(int i=0;i<suggestions.size();i++) {
                int y=dropdownY+i*20;
                if(mx>=dropdownX&&mx<dropdownX+dropdownW&&my>=y&&my<y+20)g.fill(dropdownX,y,dropdownX+dropdownW,y+20,0xFF445577);
                boolean enchantment=suggestionOwner==id&&target.kind==SearchTarget.Kind.ENCHANTMENT;
                var icon=enchantment?SearchNames.item("minecraft:enchanted_book"):SearchNames.item(suggestions.get(i));
                g.item(icon,dropdownX+2,y+2);
                g.text(font,font.plainSubstrByWidth(SearchNames.name(suggestions.get(i),enchantment),dropdownW-26),dropdownX+22,y+6,0xFFFFFFFF);
            }
        }
    }
}
