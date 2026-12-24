package chatsgate.whatsappfx.cobalt;

import java.nio.file.*;
import java.util.*;

public final class TryGo {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("standin");
        try (var server = new StandIn(dir)) {
            server.person("us", "19990000001", "800000000000001", "Ourselves");
            server.person("anna", "19990000002", "800000000000002", "Anna");
            server.tell("{do:group,id:'120363000000000001',name:'Test group',members:[anna,us]}");
            try (var go = new Lines("go", List.of(System.getProperty("wfx.go"), "--store", dir.resolve("go.db").toString(), "--spool", dir.resolve("spool").toString()),
                    Map.of("WA_STANDIN", server.address, "WM_LOG", args.length > 0 ? args[0] : ""))) {
                try {
                    System.out.println(server.link("us", go));
                    server.say("anna", "us", "A1", "text", "{conversation:'hello'}");
                    System.out.println(go.message("A1"));
                    server.say("anna", "120363000000000001", "A2", "text", "{extendedTextMessage:{text:'to the group'}}");
                    System.out.println(go.message("A2"));
                    System.out.println(go.ok("send.text", "{chat:'19990000002@s.whatsapp.net',text:'from Go'}"));
                    System.out.println(server.saw(0, "phone"));
                    System.out.println(go.ok("send.text", "{chat:'120363000000000001@g.us',text:'from Go to the group'}"));
                    System.out.println(go.ok("groups", "{}"));
                } finally {
                    System.out.println(go.tail());
                    System.out.println(server.lines.tail());
                }
            }
        }
        System.exit(0);
    }
}
