package qa;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class Capture implements ClientModInitializer {
  // Production Fabric uses intermediary names on 1.21.11.
  public void onInitializeClient() {
    var dir=FabricLoader.getInstance().getGameDir().resolve("practice-mcp");
    Thread.ofPlatform().daemon().name("Practice capture").start(()->{
      try {
        Files.createDirectories(dir.resolve("screenshots"));
        var mc=Class.forName("net.minecraft.class_310");
        var get=mc.getMethod("method_1551");
        var server=mc.getMethod("method_1558");
        var address=Class.forName("net.minecraft.class_642").getField("field_3761");
        var buffer=mc.getMethod("method_1522");
        var save=Class.forName("net.minecraft.class_318").getMethod("method_22690",
          java.io.File.class,String.class,Class.forName("net.minecraft.class_276"),int.class,Consumer.class);
        while(true){
          Thread.sleep(300);
          try(var files=Files.newDirectoryStream(dir,"*.req")){
            for(var req:files){
              String name=req.getFileName().toString();
              if(!name.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}\\.req"))continue;
              long stamp=Files.getLastModifiedTime(req).toMillis();
              if(!Files.deleteIfExists(req)||!Files.isRegularFile(dir.resolve("server.txt")))continue;
              String expected=Files.readString(dir.resolve("server.txt")).strip();
              var client=(Executor)get.invoke(null);
              if(client==null)continue;
              client.execute(()->{
                try {
                  var info=server.invoke(client);
                  if(info!=null&&expected.equals(address.get(info))&&Math.abs(System.currentTimeMillis()-stamp)<10000)
                    save.invoke(null,dir.toFile(),name.replace(".req",".png"),buffer.invoke(client),1,(Consumer<Object>)msg->{});
                }catch(Exception e){e.printStackTrace();}
              });
            }
          }catch(java.io.IOException e){System.err.println(e);}
        }
      }catch(Exception e){e.printStackTrace();}
    });
  }
}
