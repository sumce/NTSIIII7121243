package io.github.sumce.nts.core;

import org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Bounded static inventory; never defines, loads, or modifies target classes. */
public final class BytecodeInventory {
    private BytecodeInventory(){}
    public record Report(int classes,int methods,int fields,int unreadable,boolean partial,List<String> packages){}
    public static Report inspect(Path path)throws IOException{
        int[] counts=new int[4]; boolean partial=false;long bytes=0;int entries=0;
        Set<String> packages=new TreeSet<>();
        try(var zip=new ZipFile(path.toFile())){
            var it=zip.entries();
            while(it.hasMoreElements()){
                if(++entries>20000||bytes>=64L*1024*1024){partial=true;break;}
                var entry=it.nextElement();if(!entry.getName().endsWith(".class"))continue;
                int limit=(int)Math.min(1024*1024,64L*1024*1024-bytes);
                byte[] data;try(var in=zip.getInputStream(entry)){data=in.readNBytes(limit+1);}
                bytes+=data.length;if(data.length>limit){partial=true;continue;}
                try{
                    var r=new ClassReader(data);
                    int[] local=new int[2];
                    r.accept(new ClassVisitor(Opcodes.ASM9){
                        @Override public FieldVisitor visitField(int access,String name,String descriptor,String signature,Object value){local[0]++;return null;}
                        @Override public MethodVisitor visitMethod(int access,String name,String descriptor,String signature,String[] exceptions){local[1]++;return null;}
                    },ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
                    counts[0]++;counts[1]+=local[1];counts[2]+=local[0];
                    String n=r.getClassName();int i=n.lastIndexOf('/');if(i>0&&packages.size()<1000)packages.add(n.substring(0,i).replace('/','.'));
                }catch(RuntimeException ex){counts[3]++;}
            }
        }
        return new Report(counts[0],counts[1],counts[2],counts[3],partial||counts[3]>0,List.copyOf(packages));
    }
}
