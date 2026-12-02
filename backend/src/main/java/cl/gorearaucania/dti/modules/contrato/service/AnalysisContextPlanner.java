package cl.gorearaucania.dti.modules.contrato.service;

import java.util.ArrayList;
import java.util.List;

/** Plans bounded folder-analysis calls without retaining document text in the compact context. */
final class AnalysisContextPlanner {
    private final int contextTokens;
    private final int outputTokens;
    private final int safetyTokens;
    private final int maxDocumentsPerGroup;
    private final int overlapChars;
    private final int maxNewContentTokens;

    AnalysisContextPlanner(int contextTokens, int outputTokens, int safetyTokens, int maxDocumentsPerGroup) {
        this(contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,0);
    }

    AnalysisContextPlanner(int contextTokens, int outputTokens, int safetyTokens, int maxDocumentsPerGroup,int overlapChars) {
        this(contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,overlapChars,Integer.MAX_VALUE);
    }

    int overlapChars(){return overlapChars;}
    int maxNewContentTokens(){return maxNewContentTokens;}

    AnalysisContextPlanner(int contextTokens, int outputTokens, int safetyTokens, int maxDocumentsPerGroup,int overlapChars,int maxNewContentTokens) {
        if (contextTokens < 1 || outputTokens < 1 || safetyTokens < 0 || maxDocumentsPerGroup < 1)
            throw new IllegalArgumentException("Invalid analysis token budget");
        if(overlapChars<0||maxNewContentTokens<1)throw new IllegalArgumentException("Invalid request content budget");
        this.contextTokens=contextTokens; this.outputTokens=outputTokens; this.safetyTokens=safetyTokens;
        this.maxDocumentsPerGroup=maxDocumentsPerGroup;this.overlapChars=overlapChars;this.maxNewContentTokens=maxNewContentTokens;
    }

    List<List<DocumentPart>> groups(List<DocumentPart> documents, String compactContext) {
        int budget=Math.min(maxNewContentTokens,
                contextTokens-outputTokens-1800-Math.max(safetyTokens,estimateTokens(compactContext == null ? "" : compactContext)));
        if (budget < 256) throw new IllegalArgumentException("The analysis context leaves no safe input budget");
        List<List<DocumentPart>> result=new ArrayList<>(); List<DocumentPart> current=new ArrayList<>(); int used=0;
        for (DocumentPart document : documents) {
            int size=estimateTokens(document.text());
            if (size > budget) {
                if (!current.isEmpty()) { result.add(List.copyOf(current)); current.clear(); used=0; }
                for (DocumentPart part : split(document,budget)) result.add(List.of(part));
            } else {
                if (!current.isEmpty() && (used+size>budget || current.size()>=maxDocumentsPerGroup)) {
                    result.add(List.copyOf(current)); current.clear(); used=0;
                }
                current.add(document); used+=size;
            }
        }
        if (!current.isEmpty()) result.add(List.copyOf(current));
        return List.copyOf(result);
    }

    static int estimateTokens(String value) {
        if (value == null || value.isEmpty()) return 0;
        // Conservative Unicode code-point heuristic; this is not an exact provider tokenizer.
        return (int)Math.ceil(value.codePointCount(0,value.length())/1.5d);
    }

    private List<DocumentPart> split(DocumentPart document,int budget) {
        int chars=Math.max(256,(int)(budget*1.3)); List<DocumentPart> result=new ArrayList<>();
        String text=document.text(); int index=0, part=1;
        while(index<text.length()) {
            int end=Math.min(text.length(),index+chars);
            if(end<text.length()) { int boundary=text.lastIndexOf('\n',end); if(boundary>index+chars/2)end=boundary; }
            if(end<=index)end=Math.min(text.length(),index+chars);
            final int partStart=index,partEnd=end;
            List<Integer> pages=document.pageRanges().stream().filter(p->p.endOffset()>partStart&&p.startOffset()<partEnd).map(PageRange::page).distinct().toList();
            result.add(new DocumentPart(document.fileId(),document.name(),document.mimeType(),
                    text.substring(index,end),document.sha256(),part++,index,end,pages,document.pageRanges()));
            if(end>=text.length())break;
            int next=Math.max(index+1,end-overlapChars);
            if(overlapChars>0){int boundary=text.indexOf('\n',next);if(boundary>=0&&boundary<end)next=boundary+1;}
            index=next;
        }
        return result;
    }

    static boolean hasUsefulText(String text){return text!=null&&text.codePoints().anyMatch(Character::isLetterOrDigit);}

    record PageRange(int page,int startOffset,int endOffset){}

    record DocumentPart(String fileId,String name,String mimeType,String text,String sha256,int part,int startOffset,int endOffset,List<Integer> pages,List<PageRange> pageRanges) {
        DocumentPart(String fileId,String name,String mimeType,String text,String sha256) {
            this(fileId,name,mimeType,text,sha256,1,0,text==null?0:text.length(),List.of(),List.of());
        }
        DocumentPart(String fileId,String name,String mimeType,String text,String sha256,int part,int startOffset,int endOffset){this(fileId,name,mimeType,text,sha256,part,startOffset,endOffset,List.of(),List.of());}
    }
}
