package name.vantaclient.client.replay;
import java.nio.file.*;
public class Try {
    public static void main(String[] a) throws Exception {
        int w=Integer.parseInt(a[1]),h=Integer.parseInt(a[2]),n=Integer.parseInt(a[3]);
        VideoFrames.Size s=VideoFrames.output(w,h,0,0);
        VideoEncoder.Format f=new VideoEncoder.Format(s.width(),s.height(),60,false);
        Path file=Path.of(a[0]+"-"+w+".mp4"); Files.deleteIfExists(file);
        byte[] src=new byte[w*h*4], out=new byte[s.bytes()];
        java.util.Random r=new java.util.Random(1); byte[] tex=new byte[65536]; r.nextBytes(tex);
        long conv=0,t0=System.nanoTime();
        VideoEncoder e=switch(a[0]){case "mf"->new WindowsVideoEncoder(file,f);case "java"->new JavaVideoEncoder(file,f);default->new FfmpegVideoEncoder(FfmpegVideoEncoder.find(Path.of(".")),file,f);};
        long gen=0;
        for(int i=0;i<n;i++){
            long g0=System.nanoTime();
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){int p=(y*w+x)*4; int t=(tex[((y/8)&255)<<8|((x+i*3)/8&255)]&31);
                boolean top=y<h/2, lft=x<w/2; // red TL, green TR, blue BL, grey BR
                src[p]=(byte)((top&&lft?200:top?20:lft?20:120)+t); src[p+1]=(byte)((top&&!lft?200:top?20:lft?20:120)+t); src[p+2]=(byte)((!top&&lft?200:top?20:120)+t); src[p+3]=-1;}
            gen+=System.nanoTime()-g0;
            long c=System.nanoTime(); VideoFrames.convert(src,w,h,false,out,s); conv+=System.nanoTime()-c; e.write(out);
        }
        e.finish(); long total=System.nanoTime()-t0-gen;
        System.out.printf("RESULT %s %dx%d frames=%d fps=%.1f convert=%.2fms size=%dKB%n",a[0],w,h,n,n/(total/1e9),conv/1e6/n,Files.size(file)/1024);
    }
}
