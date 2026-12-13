package io.github.sumce.nts.app;

import com.formdev.flatlaf.*;
import io.github.sumce.nts.core.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentListener;
import javax.swing.event.DocumentEvent;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.*;

public final class LauncherApp {
    private final JFrame frame=new JFrame("NTS Launcher");
    private final ExecutorService workers=Executors.newVirtualThreadPerTaskExecutor();
    private final ExecutorService writer=Executors.newSingleThreadExecutor();
    private final Workspace store=new Workspace(Path.of(System.getProperty("user.home"),".nts-launcher","workspace.json"));
    private final java.util.List<Workspace.Entry> entries=new ArrayList<>();
    private final JComboBox<Workspace.Entry> profiles=new JComboBox<>();
    private final JTextField name=new JTextField(),javaPath=new JTextField(),jarPath=new JTextField(),javaHash=new JTextField(),jarHash=new JTextField();
    private final JSpinner min=new JSpinner(new SpinnerNumberModel(512,128,65536,128)),max=new JSpinner(new SpinnerNumberModel(4096,128,65536,128));
    private final JComboBox<String> gc=new JComboBox<>(new String[]{"G1GC","ZGC","ParallelGC"});
    private final JCheckBox utf=new JCheckBox("UTF-8",true),strict=new JCheckBox();
    private final JTextArea logs=area(),audit=area(),runtime=area();
    private final JLabel status=new JLabel(),summary=new JLabel(),title=new JLabel(),subtitle=new JLabel(),metrics=new JLabel();
    private final JButton launch=new JButton(),stop=new JButton(),save=new JButton(),add=new JButton(),remove=new JButton();
    private final JPanel body=new JPanel(new BorderLayout()),nav=new JPanel(),content=new JPanel(new CardLayout());
    private final javax.swing.Timer debounce=new javax.swing.Timer(500,e->saveDraft());
    private final javax.swing.Timer logTimer=new javax.swing.Timer(120,e->drainLog());
    private volatile ArrayBlockingQueue<String> logQueue=new ArrayBlockingQueue<>(128);
    private volatile AtomicLong droppedLogs=new AtomicLong();
    private final javax.swing.Timer metricTimer=new javax.swing.Timer(1000,e->updateMetrics());
    private boolean persistenceBlocked;
    private volatile Process process;
    private boolean busy,restoring,closing,advanced;
    private volatile boolean stopRequested;
    private int selected;
    private String theme="dark",language="zh",page="home";

    private String t(String zh,String en){return language.equals("zh")?zh:en;}
    private static JTextArea area(){var a=new JTextArea();a.setEditable(false);a.setLineWrap(true);a.setWrapStyleWord(true);a.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));return a;}
    private Workspace.Entry blank(){return new Workspace.Entry("Application",Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows")?"java.exe":"java").toString(),"","","",512,4096,"G1GC",true,false);}
    public void show(){
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){close();}});
        frame.setMinimumSize(new Dimension(800,600));frame.setSize(1080,740);frame.setLocationRelativeTo(null);
        debounce.setRepeats(false);logTimer.start();metricTimer.start();
        String startupError=null;
        try{var s=store.load();entries.addAll(s.profiles());selected=s.selected();theme=s.theme();language=s.language();}
        catch(NoSuchFileException ignored){}
        catch(Exception e){
            startupError=e.getMessage();persistenceBlocked=true;
            try{
                store.loadBackup();
                if(JOptionPane.showConfirmDialog(frame,t("主配置损坏，恢复上次有效备份？原文件将保留。","Workspace is damaged. Restore the last valid backup? Original data will be preserved."),"NTS",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){
                    store.recoverBackup();var s=store.load();entries.addAll(s.profiles());selected=s.selected();theme=s.theme();language=s.language();persistenceBlocked=false;startupError=null;
                }
            }catch(Exception ignored){}
        }
        if(entries.isEmpty()){
            // Import the previous profile when possible, without executing anything.
            try{var old=new ConfigStore(Path.of(System.getProperty("user.home"),".nts-launcher","profile.json")).load();
                entries.add(new Workspace.Entry("Application",old.javaPath(),old.jarPath(),old.javaSha256(),old.jarSha256(),old.minMiB(),old.maxMiB(),old.gc(),old.utf8(),true));theme=old.theme();}
            catch(Exception ignored){entries.add(blank());}
        }
        restore();wire();applyTheme();build();if(startupError!=null)status.setText(t("配置读取失败，自动保存已停用：","Workspace load failed; autosave disabled: ")+startupError);
        frame.setVisible(true);
    }
    private void wire(){
        profiles.addActionListener(e->{if(restoring||busy||process!=null)return;int next=profiles.getSelectedIndex();if(next<0||next==selected)return;if(!capture()){refreshProfiles();return;}selected=next;restore();saveDraft();});
        DocumentListener listener=new DocumentListener(){public void insertUpdate(DocumentEvent e){changed();}public void removeUpdate(DocumentEvent e){changed();}public void changedUpdate(DocumentEvent e){changed();}};
        for(var f:java.util.List.of(name,javaPath,jarPath,javaHash,jarHash))f.getDocument().addDocumentListener(listener);
        min.addChangeListener(e->changed());max.addChangeListener(e->changed());gc.addActionListener(e->changed());utf.addActionListener(e->changed());strict.addActionListener(e->{if(!restoring&&strict.isSelected()){javaHash.setText("");jarHash.setText("");status.setText(t("请输入独立来源的可信哈希","Enter independently trusted hashes"));}changed();});
        launch.addActionListener(e->launch());stop.addActionListener(e->requestStop());save.addActionListener(e->saveDraft());
        add.addActionListener(e->{if(busy||process!=null||entries.size()>=50||!capture())return;entries.add(blank());selected=entries.size()-1;restore();saveDraft();});
        remove.addActionListener(e->{if(busy||process!=null||entries.size()==1)return;if(JOptionPane.showConfirmDialog(frame,t("删除当前配置？","Remove this profile?"),"NTS",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;entries.remove(selected);selected=Math.max(0,selected-1);restore();saveDraft();});
    }
    private void changed(){if(!restoring){debounce.restart();updateSummary();}}
    private void refreshProfiles(){restoring=true;try{profiles.setModel(new DefaultComboBoxModel<>(entries.toArray(Workspace.Entry[]::new)));profiles.setSelectedIndex(selected);}finally{restoring=false;}}
    private void restore(){
        restoring=true;try{var e=entries.get(selected);name.setText(e.name());javaPath.setText(e.javaPath());jarPath.setText(e.jarPath());javaHash.setText(e.javaSha256());jarHash.setText(e.jarSha256());min.setValue(e.minMiB());max.setValue(e.maxMiB());gc.setSelectedItem(e.gc());utf.setSelected(e.utf8());strict.setSelected(e.strict());}finally{restoring=false;}
        refreshProfiles();updateSummary();
    }
    private Workspace.Entry draft(){return new Workspace.Entry(name.getText().strip(),javaPath.getText().strip(),jarPath.getText().strip(),javaHash.getText().strip(),jarHash.getText().strip(),(Integer)min.getValue(),(Integer)max.getValue(),(String)gc.getSelectedItem(),utf.isSelected(),strict.isSelected());}
    private boolean capture(){try{entries.set(selected,draft());return true;}catch(Exception e){status.setText(t("配置尚未有效：","Invalid draft: ")+e.getMessage());return false;}}
    private void saveDraft(){
        if(restoring||persistenceBlocked||!capture())return;
        refreshProfiles();
        Workspace.State state=new Workspace.State(entries,selected,theme,language);
        writer.submit(()->{try{store.save(state);}catch(Exception e){SwingUtilities.invokeLater(()->status.setText(t("保存失败：","Save failed: ")+e.getMessage()));}});
    }
    private void applyTheme(){if(theme.equals("dark"))FlatDarkLaf.setup();else FlatLightLaf.setup();UIManager.put("Component.arc",12);UIManager.put("Button.arc",12);UIManager.put("TextComponent.arc",10);UIManager.put("defaultFont",new Font(Font.DIALOG,Font.PLAIN,14));SwingUtilities.updateComponentTreeUI(frame);}
    private JButton button(String text,Runnable action){var b=new JButton(text);b.addActionListener(e->action.run());return b;}
    private JPanel vertical(){var p=new JPanel();p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));return p;}
    private JPanel row(Component... c){var p=new JPanel(new FlowLayout(FlowLayout.LEADING,8,4));for(var x:c)p.add(x);p.setAlignmentX(Component.LEFT_ALIGNMENT);return p;}
    private JPanel field(String label,JComponent c){var p=new JPanel(new BorderLayout(0,5));p.add(new JLabel(label),BorderLayout.NORTH);p.add(c);p.setMaximumSize(new Dimension(Integer.MAX_VALUE,68));p.setAlignmentX(Component.LEFT_ALIGNMENT);return p;}
    private JPanel fileField(String label,JTextField f,boolean jar){var p=new JPanel(new BorderLayout(8,0));p.add(f);p.add(button(t("浏览","Browse"),()->choose(f,jar)),BorderLayout.EAST);return field(label,p);}
    private void choose(JTextField f,boolean jar){if(busy||process!=null)return;var fc=new JFileChooser();if(jar)fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JAR","jar"));if(fc.showOpenDialog(frame)==JFileChooser.APPROVE_OPTION){f.setText(fc.getSelectedFile().getAbsolutePath());if(jar){jarHash.setText("");if(name.getText().equals("Application"))name.setText(fc.getSelectedFile().getName());}else javaHash.setText("");}}
    private void build(){
        body.removeAll();nav.removeAll();content.removeAll();body.setBorder(new EmptyBorder(0,0,0,0));nav.setLayout(new BoxLayout(nav,BoxLayout.Y_AXIS));nav.setBorder(new EmptyBorder(24,16,16,16));nav.setPreferredSize(new Dimension(192,1));
        var brand=new JLabel("NTS Launcher");brand.setFont(brand.getFont().deriveFont(Font.BOLD,21f));nav.add(brand);nav.add(Box.createVerticalStrut(8));nav.add(new JLabel("WORKSPACE  /  0.2"));
        nav.add(Box.createVerticalStrut(28));
        for(String[] v:new String[][]{{"home",t("概览","Overview")},{"runtime",t("Java 环境","Java runtimes")},{"audit",t("静态分析","Static analysis")},{"logs",t("运行日志","Process logs")},{"settings",t("设置","Settings")}}){
            JButton n=button(v[1],()->page(v[0]));n.setHorizontalAlignment(SwingConstants.LEFT);n.setMaximumSize(new Dimension(Integer.MAX_VALUE,42));nav.add(n);nav.add(Box.createVerticalStrut(8));
        }
        nav.add(Box.createVerticalGlue());nav.add(button(t("官方资源","Official resources"),()->browse("https://portswigger.net/burp/releases")));
        body.add(nav,BorderLayout.WEST);content.setBorder(new EmptyBorder(24,28,20,28));body.add(content);
        content.add(home(),"home");content.add(panel(t("Java 环境","Java runtimes"),runtime,row(button(t("发现已安装的 Java","Discover Java"),this::discoverJava))),"runtime");
        content.add(panel(t("JAR 静态分析","JAR static analysis"),audit,row(button(t("分析当前 JAR","Inspect current JAR"),this::inspect))),"audit");
        content.add(panel(t("运行日志","Process logs"),logs,row(button(t("清空","Clear"),()->logs.setText("")))),"logs");
        JPanel settings=vertical();settings.add(row(button(t("切换深浅主题","Toggle theme"),()->{theme=theme.equals("dark")?"light":"dark";applyTheme();saveDraft();}),button(t("English / 中文","中文 / English"),()->{language=language.equals("zh")?"en":"zh";build();saveDraft();})));
        settings.add(row(button(t("项目 Releases","Project releases"),()->browse("https://github.com/sumce/NTSIIII7121243/releases")),button("Java",()->browse("https://adoptium.net/"))));content.add(settings,"settings");
        status.setBorder(new EmptyBorder(9,18,9,18));body.add(status,BorderLayout.SOUTH);frame.setContentPane(body);page(page);frame.revalidate();frame.repaint();updateControls();
    }
    private JPanel home(){
        var p=vertical();title.setText(t("工作台","Overview"));title.setFont(title.getFont().deriveFont(Font.BOLD,28f));p.add(title);subtitle.setText(t("管理并启动本地 Java 应用","Manage and launch local Java applications"));p.add(subtitle);p.add(Box.createVerticalStrut(16));
        add.setText(t("新增","Add"));remove.setText(t("删除","Remove"));save.setText(t("保存","Save"));p.add(row(profiles,add,remove,save));p.add(field(t("配置名称","Profile name"),name));
        p.add(fileField(t("Java 运行环境","Java runtime"),javaPath,false));p.add(row(button(t("自动发现 Java","Discover Java"),this::discoverJava)));
        p.add(fileField(t("应用程序 JAR","Application JAR"),jarPath,true));p.add(row(button(t("从文件夹发现应用","Discover in folder"),this::discoverApps)));
        p.add(Box.createVerticalStrut(12));summary.setFont(summary.getFont().deriveFont(Font.BOLD,16f));p.add(summary);p.add(metrics);
        launch.setText(t("启动应用程序","Launch application"));launch.putClientProperty("JButton.buttonType","default");stop.setText(t("停止","Stop"));p.add(row(launch,stop,button(t("预览命令","Preview command"),this::preview),button(t("高级设置","Advanced"),()->{advanced=!advanced;build();})));
        if(advanced){strict.setText(t("严格验证（必须匹配可信 SHA-256）","Strict verification (trusted SHA-256 required)"));p.add(strict);p.add(field("Java SHA-256",javaHash));p.add(field("JAR SHA-256",jarHash));p.add(row(new JLabel("Xms MiB"),min,new JLabel("Xmx MiB"),max,new JLabel("GC"),gc,utf));p.add(new JLabel(t("默认：首次使用或文件变化时确认本地基准，不代表发布者验证。","Default: confirm local baseline on first use/change; not publisher authentication.")));}
        var outer=new JPanel(new BorderLayout());outer.add(new JScrollPane(p));return outer;
    }
    private JPanel panel(String caption,JTextArea a,JPanel controls){var p=new JPanel(new BorderLayout(0,12));var head=new JLabel(caption);head.setFont(head.getFont().deriveFont(Font.BOLD,26f));var top=vertical();top.add(head);top.add(controls);p.add(top,BorderLayout.NORTH);p.add(new JScrollPane(a));return p;}
    private void page(String p){page=p;((CardLayout)content.getLayout()).show(content,p);}
    private void updateSummary(){summary.setText(jarPath.getText().isBlank()?t("请选择一个应用程序","Select an application"):t("已选择：","Selected: ")+new File(jarPath.getText()).getName());}
    private void updateControls(){boolean free=!busy&&process==null&&!closing;save.setEnabled(!persistenceBlocked&&!closing);launch.setEnabled(free&&!closing);stop.setEnabled(process!=null&&!stopRequested);profiles.setEnabled(free);add.setEnabled(free);remove.setEnabled(free&&entries.size()>1);for(var c:java.util.List.of(name,javaPath,jarPath,javaHash,jarHash,min,max,gc,utf,strict))c.setEnabled(free);}
    private void browse(String url){try{if(Desktop.isDesktopSupported())Desktop.getDesktop().browse(URI.create(url));}catch(Exception e){error(e);}}
    private void error(Exception e){status.setText(t("错误：","Error: ")+e.getMessage());}
    private <T> void task(Callable<T> work,Consumer<T> done){
        if(busy||process!=null)return;busy=true;updateControls();status.setText(t("正在处理…","Working…"));
        workers.submit(()->{try{T result=work.call();SwingUtilities.invokeLater(()->{busy=false;updateControls();if(!closing){status.setText(t("完成","Done"));done.accept(result);}});}catch(Exception e){SwingUtilities.invokeLater(()->{busy=false;updateControls();error(e);});}});
    }
    private void discoverJava(){task(RuntimeDiscovery::javaRuntimes,list->{runtime.setText(String.join("\n",list.stream().map(Object::toString).toList()));if(list.isEmpty()){status.setText(t("未发现 Java","No Java runtime found"));return;}Object choice=JOptionPane.showInputDialog(frame,t("选择 Java 环境（未执行发现的程序）","Select a Java runtime (not executed)"),"Java",JOptionPane.PLAIN_MESSAGE,null,list.toArray(),list.getFirst());if(choice instanceof RuntimeDiscovery.RuntimeInfo info){javaPath.setText(info.executable().toString());javaHash.setText("");page("home");}});}
    private void discoverApps(){if(busy||process!=null)return;var fc=new JFileChooser();fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);if(fc.showOpenDialog(frame)!=JFileChooser.APPROVE_OPTION)return;Path folder=fc.getSelectedFile().toPath();task(()->RuntimeDiscovery.applications(folder),list->{if(list.isEmpty()){status.setText(t("未发现可启动 JAR","No executable JAR found"));return;}Object choice=JOptionPane.showInputDialog(frame,t("选择应用","Select application"),"JAR",JOptionPane.PLAIN_MESSAGE,null,list.toArray(),list.getFirst());if(choice instanceof RuntimeDiscovery.ApplicationInfo a){jarPath.setText(a.jar().toString());name.setText(a.title());jarHash.setText("");}});}
    private void inspect(){if(jarPath.getText().isBlank())return;Path p=Path.of(jarPath.getText());task(()->{var basic=JarAudit.inspect(p);var inv=BytecodeInventory.inspect(p);return "SHA-256: "+basic.sha256()+"\nEntries: "+basic.entries()+"\nClasses: "+inv.classes()+"  Methods: "+inv.methods()+"  Fields: "+inv.fields()+"\nPartial: "+(basic.partial()||inv.partial())+"\nUnreadable classes: "+inv.unreadable()+"\n\n"+String.join("\n",basic.observations())+"\n\nPackages\n"+String.join("\n",inv.packages());},audit::setText);}
    private void preview(){try{var e=draft();var p=e.verified("0".repeat(64),"0".repeat(64),theme);var a=area();a.setText(String.join("\n",Launcher.command(p,Path.of(e.javaPath()),Path.of(e.jarPath()))));a.setRows(12);a.setColumns(55);JOptionPane.showMessageDialog(frame,new JScrollPane(a),t("命令参数（每行一个）","Command arguments (one per line)"),JOptionPane.INFORMATION_MESSAGE);}catch(Exception ex){error(ex);}}
    private void launch(){
        final Workspace.Entry e;try{e=draft();if(e.javaPath().isBlank()||e.jarPath().isBlank())throw new IllegalArgumentException(t("请选择 Java 和应用程序","Select Java and application"));}catch(Exception x){error(x);return;}
        task(()->Workspace.check(e),check->{
            if(check.changed()){
                String message=t("首次使用或文件已变化。确认你信任文件来源，再保存本地完整性基准并启动？","First use or file changed. Confirm you trust the source before saving a local baseline and launching.")+"\n\nJava: "+check.runtime().executable()+"\nJAR: "+check.application().jar()+"\n\nJava SHA-256: "+check.javaHash()+"\nJAR SHA-256: "+check.jarHash();
                if(JOptionPane.showConfirmDialog(frame,message,t("确认文件","Confirm files"),JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
            }
            var pinned=e.baseline(check.javaHash(),check.jarHash());
            javaHash.setText(pinned.javaSha256());jarHash.setText(pinned.jarSha256());saveDraft();
            start(pinned.verified(check.javaHash(),check.jarHash(),theme));
        });
    }
    private void start(Profile p){
        busy=true;stopRequested=false;logs.setText("");logQueue=new ArrayBlockingQueue<>(128);droppedLogs=new AtomicLong();final var queue=logQueue;final var dropped=droppedLogs;updateControls();status.setText(t("正在启动…","Launching…"));
        workers.submit(()->{Process child=null;try{
            child=Launcher.start(p);process=child;final Process running=child;
            SwingUtilities.invokeLater(()->{busy=false;updateControls();status.setText("PID "+running.pid());});
            if(closing||stopRequested)child.destroy();
            var reader=workers.submit(()->{try(var in=new InputStreamReader(running.getInputStream(),StandardCharsets.UTF_8)){char[] buf=new char[2048];for(int n;(n=in.read(buf))!=-1;){String s=new String(buf,0,n);if(!queue.offer(s)){queue.poll();dropped.incrementAndGet();queue.offer(s);}}}catch(IOException ignored){}});
            int exit=child.waitFor();try{reader.get(2,TimeUnit.SECONDS);}catch(Exception ignored){reader.cancel(true);}
            SwingUtilities.invokeLater(()->{drainLog();status.setText(t("已退出，代码 ","Exited, code ")+exit);});
        }catch(Exception ex){if(child!=null&&child.isAlive())child.destroy();SwingUtilities.invokeLater(()->error(ex));}
        finally{process=null;SwingUtilities.invokeLater(()->{busy=false;updateControls();if(closing)finishClose();});}});
    }
    private void drainLog(){StringBuilder sb=new StringBuilder();long lost=droppedLogs.getAndSet(0);if(lost>0)sb.append("[...").append(lost).append(t(" 个日志块已省略"," log chunks omitted")).append("...]\n");for(int i=0;i<128;i++){String s=logQueue.poll();if(s==null)break;sb.append(s);}if(!sb.isEmpty()){logs.append(sb.toString());int excess=logs.getDocument().getLength()-100000;if(excess>0)try{logs.getDocument().remove(0,excess);}catch(javax.swing.text.BadLocationException ignored){}}}
    private void updateMetrics(){
        Process p=process;
        if(p==null||!p.isAlive()){metrics.setText(t("进程未运行","Process not running"));return;}
        var info=p.info();
        String elapsed=info.startInstant().map(i->java.time.Duration.between(i,java.time.Instant.now()).toSeconds()+" s").orElse("—");
        String cpu=info.totalCpuDuration().map(d->String.format(Locale.ROOT,"%.2f s",d.toMillis()/1000.0)).orElse("—");
        metrics.setText("PID "+p.pid()+"  ·  "+t("运行时间 ","Uptime ")+elapsed+"  ·  CPU "+cpu);
    }
    private void requestStop(){Process p=process;if(p==null)return;stopRequested=true;updateControls();workers.submit(()->{p.destroy();try{if(!p.waitFor(5,TimeUnit.SECONDS))p.destroyForcibly();}catch(InterruptedException e){Thread.currentThread().interrupt();}});}
    private void close(){if(busy&&process==null){status.setText(t("请等待当前检查结束","Wait for current operation"));return;}if(process!=null&&JOptionPane.showConfirmDialog(frame,t("停止应用并退出？","Stop application and exit?"),"NTS",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;closing=true;debounce.stop();saveDraft();if(process!=null)requestStop();else finishClose();}
    private void finishClose(){logTimer.stop();metricTimer.stop();frame.dispose();writer.shutdown();workers.shutdown();}
}
