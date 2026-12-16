#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "mobi.h"
#define LIMIT (16u*1024u*1024u)
JNIEXPORT jbyteArray JNICALL Java_io_leafbooks_reader_NativeMobi_markup(JNIEnv *env,jclass cls,jstring path){
    (void)cls;
    if(!path)return NULL;
    const char *name=(*env)->GetStringUTFChars(env,path,NULL);
    if(!name)return NULL;
    MOBIData *m=mobi_init();
    MOBI_RET ret=m?mobi_load_filename(m,name):MOBI_ERROR;
    (*env)->ReleaseStringUTFChars(env,path,name);
    if(!m)return NULL;
    if(ret!=MOBI_SUCCESS||mobi_is_encrypted(m)){mobi_free(m);return NULL;}
    MOBIRawml *raw=mobi_init_rawml(m);
    jbyteArray result=NULL;
    if(raw&&mobi_parse_rawml(raw,m)==MOBI_SUCCESS){
        size_t size=0;
        for(MOBIPart *p=raw->markup;p;p=p->next){
            if(p->size>=LIMIT||size>LIMIT-p->size-1){size=0;break;}
            size+=p->size+1;
        }
        if(size>0){
            result=(*env)->NewByteArray(env,(jsize)size);
            if(result){size_t offset=0;const jbyte sep='\n';
                for(MOBIPart *p=raw->markup;p;p=p->next){
                    (*env)->SetByteArrayRegion(env,result,(jsize)offset,(jsize)p->size,(const jbyte*)p->data);
                    offset+=p->size;(*env)->SetByteArrayRegion(env,result,(jsize)offset++,1,&sep);
                }
            }
        }
    }
    if(raw)mobi_free_rawml(raw);
    mobi_free(m);
    return result;
}
