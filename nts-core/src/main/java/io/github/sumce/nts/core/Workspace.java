package io.github.sumce.nts.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Draft configuration is independent from a verified launch profile. */
public final class Workspace {
    public record Entry(String name,String javaPath,String jarPath,String javaSha256,String jarSha256,
                        int minMiB,int maxMiB,String gc,boolean utf8,boolean strict) {
        public Entry {
            name=Objects.requireNonNullElse(name,"Application");
            javaPath=Objects.requireNonNullElse(javaPath,"");
            jarPath=Objects.requireNonNullElse(jarPath,"");
            javaSha256=Objects.requireNonNullElse(javaSha256,"");
            jarSha256=Objects.requireNonNullElse(jarSha256,"");
            if(name.isBlank()||name.length()>120||minMiB<128||maxMiB<minMiB||maxMiB>65536||
                !Set.of("G1GC","ZGC","ParallelGC").contains(gc))throw new IllegalArgumentException("Invalid profile settings");
            if(!javaSha256.isBlank())javaSha256=Integrity.normalize(javaSha256);
            if(!jarSha256.isBlank())jarSha256=Integrity.normalize(jarSha256);
        }
        public Profile verified(String javaHash,String jarHash,String theme) {
            return new Profile(javaPath,javaHash,jarPath,jarHash,minMiB,maxMiB,gc,utf8,theme);
        }
        public Entry baseline(String j,String a){return new Entry(name,javaPath,jarPath,j,a,minMiB,maxMiB,gc,utf8,strict);}
        @Override public String toString(){return name;}
    }
    public record State(List<Entry> profiles,int selected,String theme,String language) {
        public State {
            profiles=List.copyOf(profiles);
            if(profiles.isEmpty()||profiles.size()>50||selected<0||selected>=profiles.size())throw new IllegalArgumentException("Invalid workspace");
            if(!Set.of("dark","light").contains(theme)||!Set.of("zh","en").contains(language))throw new IllegalArgumentException("Invalid preferences");
        }
    }
    public record Check(RuntimeDiscovery.RuntimeInfo runtime,RuntimeDiscovery.ApplicationInfo application,String javaHash,String jarHash,boolean changed) {}
    private final Path file;
    private final ObjectMapper mapper=new ObjectMapper();
    public Workspace(Path file){this.file=file.toAbsolutePath();}
    public State load() throws IOException { return read(file); }
    private State read(Path source) throws IOException {
        try(var in=Files.newInputStream(source)){
            byte[] bytes=in.readNBytes(262145);if(bytes.length>262144)throw new IOException("Workspace exceeds limit");
            return mapper.readValue(bytes,State.class);
        }
    }
    private Path backup(){return file.resolveSibling(file.getFileName()+".bak");}
    public State loadBackup() throws IOException {return read(backup());}
    /** Preserve invalid primary data before explicitly restoring a valid backup. */
    public synchronized Path recoverBackup() throws IOException {
        State state=loadBackup();
        Path preserved=null;
        if(Files.exists(file)){
            preserved=Files.createTempFile(file.getParent(),"workspace-recovery-",".json");
            try{Files.copy(file,preserved,StandardCopyOption.REPLACE_EXISTING);}
            catch(IOException ex){Files.deleteIfExists(preserved);throw ex;}
        }
        write(file,mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(state));
        return preserved;
    }
    public synchronized void save(State state)throws IOException {
        byte[] data=mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(state);
        if(data.length>262144)throw new IOException("Workspace exceeds limit");
        Files.createDirectories(file.getParent());
        if(Files.exists(file)){
            State previous=read(file); // Never silently replace a malformed workspace.
            write(backup(),mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(previous));
        }
        write(file,data);
    }
    private static void write(Path target,byte[] data)throws IOException{
        if(data.length>262144)throw new IOException("Workspace exceeds limit");
        Path tmp=Files.createTempFile(target.getParent(),".workspace-",".tmp");
        try{Files.write(tmp,data);Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(tmp);}
    }
    public static Check check(Entry e)throws IOException{
        var j=RuntimeDiscovery.inspectJava(Path.of(e.javaPath()));
        var a=RuntimeDiscovery.inspectJar(Path.of(e.jarPath()));
        if(j.major()>0&&a.minimumJava()>j.major())throw new IOException("Java "+j.major()+" is too old; main class requires at least "+a.minimumJava());
        String jh=Integrity.sha256(j.executable()),ah=Integrity.sha256(a.jar());
        boolean changed=!jh.equals(e.javaSha256())||!ah.equals(e.jarSha256());
        if(e.strict()&&changed)throw new IOException("Strict verification requires matching trusted SHA-256 values");
        return new Check(j,a,jh,ah,changed);
    }
}
