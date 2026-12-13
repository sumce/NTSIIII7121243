package io.github.sumce.nts.app;
import com.formdev.flatlaf.FlatDarkLaf;
import javax.swing.*;
public final class Bootstrap {
    private Bootstrap(){}
    public static void main(String[] args){
        if(args.length==1&&args[0].equals("--verify-runtime")){
            FlatDarkLaf.setup();
            new JPanel();
            System.out.println("Swing, FlatLaf and executable classpath verified");
            return;
        }
        SwingUtilities.invokeLater(()->{FlatDarkLaf.setup();new LauncherApp().show();});
    }
}
