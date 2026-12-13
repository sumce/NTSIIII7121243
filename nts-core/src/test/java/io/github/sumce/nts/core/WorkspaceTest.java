package io.github.sumce.nts.core;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import static org.junit.jupiter.api.Assertions.*;
class WorkspaceTest {
    @TempDir Path dir;
    @Test void draftRoundTrip() throws Exception {
        var entry=new Workspace.Entry("Draft","","","","",512,4096,"G1GC",true,false);
        var state=new Workspace.State(List.of(entry),0,"dark","zh");
        var store=new Workspace(dir.resolve("workspace.json"));store.save(state);assertEquals(state,store.load());
    }
    @Test void backupAndRecovery() throws Exception {
        Path file=dir.resolve("workspace.json");
        var store=new Workspace(file);
        var a=new Workspace.State(List.of(new Workspace.Entry("A","","","","",512,4096,"G1GC",true,false)),0,"dark","zh");
        var b=new Workspace.State(List.of(new Workspace.Entry("B","","","","",512,4096,"G1GC",true,false)),0,"light","en");
        store.save(a);store.save(b);
        assertEquals(a,store.loadBackup());
        Files.writeString(file,"broken");
        assertThrows(java.io.IOException.class,()->store.save(b));
        assertEquals("broken",Files.readString(file));
        Path preserved=store.recoverBackup();
        assertEquals("broken",Files.readString(preserved));
        assertEquals(a,store.load());
    }
    @Test void invalidHeap(){assertThrows(IllegalArgumentException.class,()->new Workspace.Entry("App","","","","",2048,512,"G1GC",true,false));}
    @Test void discoveryAndInventory()throws Exception{
        Path path=dir.resolve("example.jar");var manifest=new Manifest();manifest.getMainAttributes().putValue("Manifest-Version","1.0");manifest.getMainAttributes().putValue("Main-Class","sample.Main");
        var cw=new ClassWriter(0);cw.visit(Opcodes.V21,Opcodes.ACC_PUBLIC,"sample/Main",null,"java/lang/Object",null);
        cw.visitField(Opcodes.ACC_PUBLIC,"x","I",null,null).visitEnd();cw.visitEnd();
        try(var out=new JarOutputStream(Files.newOutputStream(path),manifest)){out.putNextEntry(new JarEntry("sample/Main.class"));out.write(cw.toByteArray());out.closeEntry();}
        assertEquals(21,RuntimeDiscovery.inspectJar(path).minimumJava());
        assertEquals(1,RuntimeDiscovery.applications(dir).size());
        var report=BytecodeInventory.inspect(path);assertEquals(1,report.classes());assertEquals(1,report.fields());assertEquals(List.of("sample"),report.packages());
    }
    @Test void detectsCurrentRuntime() throws Exception {
        var runtimes=RuntimeDiscovery.javaRuntimes();assertFalse(runtimes.isEmpty());assertTrue(runtimes.getFirst().major()>=21);
    }
}
