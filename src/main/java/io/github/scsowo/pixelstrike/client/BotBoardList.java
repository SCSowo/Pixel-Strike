package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;

import static io.github.scsowo.pixelstrike.client.EquipmentAdminList.*;

/** Shared guns occur once per eligible team, on exactly one side of its transfer list. */
final class BotBoardList {
    record Gun(Entry item,String team,boolean ctSelected,boolean tSelected) {}

    static final class Column {
        final boolean ct,selected;
        private final List<Entry> shown=new ArrayList<>();
        private int total,offset;

        Column(boolean ct,boolean selected) {
            this.ct=ct;
            this.selected=selected;
        }
        int size() {return shown.size();}
        int total() {return total;}
        int offset() {return offset;}
        int last() {return Math.max(0,size()-ROWS);}
        void scrollTo(int start) {offset=Math.max(0,Math.min(last(),start));}
        Entry row(int i) {
            return i>=0 && i<ROWS && offset+i<size()?shown.get(offset+i):null;
        }
        private void refresh(List<Gun> guns,String needle,boolean reset) {
            shown.clear();
            total=0;
            for(var gun:guns) {
                if(!gun.team.isEmpty() && !gun.team.equals(ct?"CT":"T")) continue;
                if((ct?gun.ctSelected:gun.tSelected)!=selected) continue;
                total++;
                if(gun.item.matches(needle)) shown.add(gun.item);
            }
            scrollTo(reset?0:offset);
        }
    }

    final List<Column> columns=List.of(new Column(true,false),new Column(true,true),
            new Column(false,false),new Column(false,true));
    private List<Gun> guns=List.of();
    private String query="";

    String query() {return query;}
    void filter(String value) {
        query=value;
        refresh(true);
    }
    void accept(List<Gun> entries) {
        guns=entries;
        refresh(false);
    }
    private void refresh(boolean reset) {
        String needle=normalize(query);
        for(var column:columns) column.refresh(guns,needle,reset);
    }
}
