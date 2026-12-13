package io.github.sumce.nts.core;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

/** Read-only discovery. Does not execute discovered runtimes or application files. */
public final class RuntimeDiscovery {
    private RuntimeDiscovery() {}
    public record RuntimeInfo(Path executable, String version, String architecture, int major) {
        @Override public String toString() { return version+" · "+architecture+" · "+executable; }
    }
    public record ApplicationInfo(Path jar, String title, String version, String mainClass, int minimumJava) {
        @Override public String toString() { return title+" · "+version+" · "+jar.getFileName(); }
    }
    public static RuntimeInfo inspectJava(Path file) throws IOException {
        Path exe = Launcher.checkedFile(file.toString());
        if (!Files.isExecutable(exe) || !Set.of("java","java.exe").contains(exe.getFileName().toString().toLowerCase(Locale.ROOT)))
            throw new IOException("Not a Java executable");
        Path release = exe.getParent().getParent().resolve("release");
        Properties props = new Properties();
        if (Files.isRegularFile(release)) {
            try (var in = Files.newInputStream(release)) {
                byte[] bytes = in.readNBytes(65537);
                if (bytes.length > 65536) throw new IOException("JDK release metadata too large");
                props.load(new ByteArrayInputStream(bytes));
            }
        }
        String version = unquote(props.getProperty("JAVA_VERSION","unknown"));
        String arch = unquote(props.getProperty("OS_ARCH","unknown"));
        int major=0;
        try { String v=version.startsWith("1.")?version.substring(2):version; major=Integer.parseInt(v.split("[^0-9]")[0]); } catch (RuntimeException ignored) {}
        return new RuntimeInfo(exe,version,arch,major);
    }
    private static String unquote(String s){return s.replace("\"","");}
    public static List<RuntimeInfo> javaRuntimes() {
        var roots = new LinkedHashSet<Path>();
        var candidates = new LinkedHashSet<Path>();
        String name = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows")?"java.exe":"java";
        candidates.add(Path.of(System.getProperty("java.home"),"bin",name));
        for (String key: List.of("JAVA_HOME","JDK_HOME")) {String v=System.getenv(key);if(v!=null&&!v.isBlank()) candidates.add(Path.of(v,"bin",name));}
        String path=System.getenv("PATH");
        if(path!=null) for(String s:path.split(java.util.regex.Pattern.quote(File.pathSeparator),-1)) if(!s.isBlank()&&candidates.size()<128) try{Path p=Path.of(s);if(p.isAbsolute())candidates.add(p.resolve(name));}catch(InvalidPathException ignored){}
        for(String key:List.of("ProgramFiles","ProgramFiles(x86)")) {
            String v=System.getenv(key);if(v!=null)for(String child:List.of("Java","Eclipse Adoptium","Microsoft","Amazon Corretto"))roots.add(Path.of(v,child));
        }
        roots.add(Path.of("/usr/lib/jvm"));roots.add(Path.of("/Library/Java/JavaVirtualMachines"));roots.add(Path.of(System.getProperty("user.home"),".jdks"));
        for(Path root:roots) if(Files.isDirectory(root)) try(var entries=Files.list(root)){
            entries.limit(128).forEach(p->{candidates.add(p.resolve("bin").resolve(name));candidates.add(p.resolve("Contents/Home/bin").resolve(name));});
        } catch(IOException|SecurityException ignored){}
        var result=new LinkedHashMap<Path,RuntimeInfo>();
        for(Path candidate:candidates)try{var info=inspectJava(candidate);result.putIfAbsent(info.executable(),info);}catch(IOException|RuntimeException ignored){}
        return List.copyOf(result.values());
    }
    public static ApplicationInfo inspectJar(Path file) throws IOException {
        Path jar=Launcher.checkedFile(file.toString());
        if(!jar.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))throw new IOException("Select a JAR");
        try(var zip=new ZipFile(jar.toFile())){
            var entry=zip.getEntry("META-INF/MANIFEST.MF");
            if(entry==null)throw new IOException("JAR has no manifest");
            Manifest manifest;
            try(var in=zip.getInputStream(entry)){
                byte[] data=in.readNBytes(65537);if(data.length>65536)throw new IOException("Manifest exceeds limit");
                manifest=new Manifest(new ByteArrayInputStream(data));
            }
            var a=manifest.getMainAttributes();
            String main=a.getValue("Main-Class");
            if(main==null||main.isBlank())throw new IOException("JAR has no Main-Class");
            if(a.getValue("Launcher-Agent-Class")!=null)throw new IOException("JAR declares a launcher agent");
            var cls=zip.getEntry(main.replace('.','/')+".class");
            int minimum=0;
            if(cls!=null)try(var in=zip.getInputStream(cls)){
                byte[] h=in.readNBytes(8);
                if(h.length==8&&h[0]==(byte)0xca&&h[1]==(byte)0xfe&&h[2]==(byte)0xba&&h[3]==(byte)0xbe)minimum=Math.max(0,(((h[6]&255)<<8)|(h[7]&255))-44);
            }
            return new ApplicationInfo(jar,Objects.requireNonNullElse(a.getValue("Implementation-Title"),jar.getFileName().toString()),Objects.requireNonNullElse(a.getValue("Implementation-Version"),"unknown"),main,minimum);
        }
    }
    public static List<ApplicationInfo> applications(Path folder) throws IOException {
        var result=new ArrayList<ApplicationInfo>();
        try(var entries=Files.walk(folder,2)){
            var paths=entries.limit(2000).filter(p->Files.isRegularFile(p)&&p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).limit(100).toList();
            for(Path p:paths)try{result.add(inspectJar(p.toAbsolutePath()));}catch(IOException|RuntimeException ignored){}
        }
        return List.copyOf(result);
    }
}
