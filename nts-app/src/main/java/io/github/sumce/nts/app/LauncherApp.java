package io.github.sumce.nts.app;

import io.github.sumce.nts.core.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.*;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;

public final class LauncherApp extends Application {
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final ConfigStore store = new ConfigStore(Path.of(System.getProperty("user.home"), ".nts-launcher", "profile.json"));
    private final TextField javaPath = new TextField(), javaHash = new TextField(), jarPath = new TextField(), jarHash = new TextField();
    private final Spinner<Integer> min = new Spinner<>(128,65536,512,128), max = new Spinner<>(128,65536,4096,128);
    private final ComboBox<String> gc = new ComboBox<>();
    private final CheckBox utf = new CheckBox("UTF-8");
    private final TextArea log = new TextArea(), auditOutput = new TextArea();
    private final Label status = new Label("Ready / 就绪");
    private final Button launch = new Button("Launch / 启动"), stop = new Button("Stop / 停止");
    private volatile Process process;
    private volatile boolean closing;
    private Scene scene;
    private boolean dark = true;
    @Override public void start(Stage stage) {
        javaPath.setText(Path.of(System.getProperty("java.home"), "bin",
            System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win") ? "java.exe" : "java").toString());
        javaHash.setPromptText("Trusted SHA-256"); jarHash.setPromptText("Trusted SHA-256");
        gc.getItems().addAll("G1GC","ZGC","ParallelGC"); gc.setValue("G1GC"); utf.setSelected(true);
        log.setEditable(false); log.setWrapText(true); auditOutput.setEditable(false); auditOutput.setWrapText(true);
        stop.setDisable(true); launch.getStyleClass().add("primary");
        launch.setOnAction(e -> launch()); stop.setOnAction(e -> { Process p = process; if(p != null) p.destroy(); });
        var form = new VBox(12, heading("Launch configuration / 启动配置"),
            fileField("Java executable", javaPath, stage, false), field("Java SHA-256", javaHash),
            fileField("Application JAR", jarPath, stage, true), field("JAR SHA-256", jarHash),
            new HBox(12, field("Initial MiB",min), field("Maximum MiB",max),field("GC",gc)), utf,
            new Label("Only use hashes from a trusted source. A matching hash does not prove publisher identity."),
            new HBox(10, launch, stop, button("Save / 保存", () -> { try { Profile p = profile(); task(() -> {store.save(p); return "Profile saved";}, s -> status.setText(s)); } catch(Exception x) {error(x);} }),
            button("Load / 读取", () -> task(store::load, this::restore))));
        var scroll = new ScrollPane(form); scroll.setFitToWidth(true);
        var audit = new VBox(12, heading("Static JAR audit / 静态审计"),
            new Label("Read-only inspection; does not execute or extract the JAR."),
            button("Inspect selected JAR / 检查", () -> {
                String path = jarPath.getText();
                task(() -> JarAudit.inspect(Path.of(path)), r -> auditOutput.setText("SHA-256: "+r.sha256()+"\nEntries: "+r.entries()+" | Classes: "+r.classes()+" | Max class major: "+r.maxMajor()+"\nPartial: "+r.partial()+"\n\n"+String.join("\n",r.observations())));
            }), auditOutput);
        VBox.setVgrow(auditOutput, Priority.ALWAYS);
        var logs = new VBox(12, heading("Process output / 运行日志"), log); VBox.setVgrow(log,Priority.ALWAYS);
        var resources = new VBox(12, heading("Official resources / 官方资源"),
            new Label("Download software from official publishers and follow their licensing terms."),
            button("Burp Suite releases", () -> getHostServices().showDocument("https://portswigger.net/burp/releases")),
            button("Eclipse Adoptium", () -> getHostServices().showDocument("https://adoptium.net/")));
        var content = new StackPane(scroll); content.getStyleClass().add("content");
        var nav = new VBox(12, heading("NTS Launcher"), new Label("WORKSPACE"),
            button("Launch / 启动", () -> content.getChildren().setAll(scroll)),
            button("Audit / 审计", () -> content.getChildren().setAll(audit)),
            button("Logs / 日志", () -> content.getChildren().setAll(logs)),
            button("Resources / 资源", () -> content.getChildren().setAll(resources)),
            button("Toggle theme / 切换主题", () -> {dark=!dark; theme();}));
        nav.getStyleClass().add("nav"); nav.setPrefWidth(205); nav.setFillWidth(true);
        var root = new BorderPane(content); root.setLeft(nav); root.setBottom(status); BorderPane.setMargin(status,new Insets(10,20,12,20));
        scene = new Scene(root, 1080, 720); theme(); stage.setScene(scene); stage.setMinWidth(780);stage.setMinHeight(560);stage.setTitle("NTS Launcher");stage.show();
    }
    private void theme() { scene.getStylesheets().setAll(getClass().getResource(dark?"/dark.css":"/light.css").toExternalForm()); }
    private Label heading(String text) {var l=new Label(text);l.getStyleClass().add("heading");return l;}
    private VBox field(String title, javafx.scene.Node node) {return new VBox(5,new Label(title),node);}
    private VBox fileField(String title, TextField input, Stage stage, boolean jar) {
        var browse=button("Browse", () -> {var f=new FileChooser(); if(jar)f.getExtensionFilters().add(new FileChooser.ExtensionFilter("Java archives","*.jar"));var selected=f.showOpenDialog(stage);if(selected!=null)input.setText(selected.getAbsolutePath());});
        var row=new HBox(8,input,browse); HBox.setHgrow(input,Priority.ALWAYS);return field(title,row);
    }
    private Button button(String label,Runnable callback) {var b=new Button(label);b.setMaxWidth(Double.MAX_VALUE);b.setOnAction(e->callback.run());return b;}
    private Profile profile() {return new Profile(javaPath.getText(),javaHash.getText().strip(),jarPath.getText(),jarHash.getText().strip(),min.getValue(),max.getValue(),gc.getValue(),utf.isSelected(),dark?"dark":"light");}
    private void restore(Profile p) {javaPath.setText(p.javaPath());javaHash.setText(p.javaSha256());jarPath.setText(p.jarPath());jarHash.setText(p.jarSha256());min.getValueFactory().setValue(p.minMiB());max.getValueFactory().setValue(p.maxMiB());gc.setValue(p.gc());utf.setSelected(p.utf8());dark=p.theme().equals("dark");theme();status.setText("Profile loaded");}
    private <T> void task(Callable<T> work,java.util.function.Consumer<T> done) {
        workers.submit(() -> {try {T result=work.call(); Platform.runLater(()->done.accept(result));}catch(Exception e){Platform.runLater(()->error(e));}});
    }
    private void error(Exception e) {status.setText("Error: "+e.getMessage());}
    private void launch() {
        final Profile p; try {p=profile();}catch(Exception e){error(e);return;}
        launch.setDisable(true);status.setText("Verifying files…");log.clear();
        workers.submit(() -> {
            Process child=null;
            try {
                child=Launcher.start(p);process=child;
                if(closing){child.destroy();return;}
                long pid=child.pid();Platform.runLater(()->{stop.setDisable(false);status.setText("Running · PID "+pid);});
                try(var reader=new InputStreamReader(child.getInputStream(),StandardCharsets.UTF_8)){
                    char[] buf=new char[2048]; for(int n;(n=reader.read(buf))!=-1;){
                        String chunk=new String(buf,0,n);
                        // Limit outstanding UI work with backpressure.
                        var ack=new CountDownLatch(1);
                        Platform.runLater(()->{try {log.appendText(chunk);if(log.getLength()>100000)log.deleteText(0,log.getLength()-100000);}finally{ack.countDown();}});
                        if(!ack.await(5,TimeUnit.SECONDS))break;
                    }
                }
                if(child.isAlive())child.destroy();
                int exit=child.waitFor(); Platform.runLater(()->status.setText("Exited · code "+exit));
            }catch(Exception e){if(child!=null && child.isAlive())child.destroy();Platform.runLater(()->error(e));}
            finally{process=null;Platform.runLater(()->{launch.setDisable(false);stop.setDisable(true);});}
        });
    }
    @Override public void stop(){closing=true;Process p=process;if(p!=null&&p.isAlive())p.destroy();workers.shutdownNow();}
    public static void main(String[] args){launch(args);}
}
