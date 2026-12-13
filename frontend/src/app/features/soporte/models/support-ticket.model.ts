export interface Page<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface SupportTicketSummary {
  idTicket: number;
  codigoTicket: string;
  emailRemitente: string;
  asunto: string;
  estadoTicket: 'Nuevo' | 'En Progreso' | 'Resuelto' | 'Descartado';
  fechaEnvioCorreo: string | null;
  categoria: string | null;
  prioridad: string | null;
  modoComunicacion?: 'NORMAL' | 'INTERNO';
  idCategoria?: number | null;
  solucion?: string | null;
  fechaResolucion?: string | null;
  ultimoComentario?: string | null;
  idFuncionarioTecnico: number | null;
  tecnicoResponsable: string | null;
  funcionarioSolicitante: {idFuncionario:number;nombreCompleto:string;rut:string;correoInstitucional:string;unidadOrganizacional?:string|null;siglaUnidadOrganizacional?:string|null}|null;
}

export interface SupportRequesterTicketSummary {idTicket:number;codigoTicket:string;asunto:string;estadoTicket:'Nuevo'|'En Progreso'|'Resuelto'|'Descartado';categoria:string|null;prioridad:string|null;fechaCreacion:string;idFuncionarioTecnico:number|null;tecnicoResponsable:string|null;}

export interface SupportTicketConversation {
  idConversacion: number;
  gmailThreadId: string;
  fechaCreacion: string;
}

export interface SupportTicketDetail extends SupportTicketSummary {
  fechaCreacionTicket: string;
  conversaciones: SupportTicketConversation[];
  idCategoria: number | null;
  modoComunicacion: 'NORMAL' | 'INTERNO';
  solucion: string | null;
}

export interface SupportTicketMessage {
  idMensaje: number;
  gmailMessageId: string;
  remitenteExterior: string | null;
  remitenteOriginal: string | null;
  asunto: string;
  cuerpo: string;
  fechaEnvioOriginal: string | null;
  direccion: 'ENTRANTE' | 'SALIENTE';
}
export interface SupportTicketCommunicationChannel {
  idCanal:number;channel:'NORMAL'|'INTERNO';gmailThreadId:string|null;status:'CREANDO'|'ACTIVO'|'FALLIDO';lastError:string|null;updatedAt:string;
}
export interface SupportTicketGmailChannelMessage {
  idMensaje:number;gmailMessageId:string;sender:string|null;recipientsTo:string|null;recipientsCc:string|null;subject:string;body:string;sentAt:string|null;direction:'ENTRANTE'|'SALIENTE';
}
export interface SupportTicketTimelineItem {
  id:string;occurredAt:string|null;kind:'MENSAJE'|'AUDITORIA'|'NOTIFICACION';actor:string|null;
  description:string|null;channel:'NORMAL'|'INTERNO'|'SIN_CANAL_HISTORICO';direction:'ENTRANTE'|'SALIENTE'|null;notificationStatus:string|null;
}

export interface SupportCategory { id: number; name: string; }
export interface SupportPriority { name: 'Baja' | 'Media' | 'Alta' | 'Critica'; }
export interface SupportTechnician { id: number; name: string; email: string; role: 'PersonalDTI' | 'JefeDTI'; }
export interface SupportTicketAudit { id: number; event: string; actor: string; oldValue: string | null; newValue: string | null; comment: string | null; createdAt: string; }
export interface SupportTicketNotification { id: number; event: string; recipient: string; cc:string|null; channel:'NORMAL'|'INTERNO'|null; status: 'PENDIENTE' | 'PROCESANDO' | 'ENVIADA' | 'FALLIDA' | 'RESULTADO_INCIERTO' | 'ESPERA_DECISION'; attempts: number; lastError: string | null; createdAt: string; sentAt: string | null; }
export interface SupportTicketHistoricalEvent {
  id:number;event:'Asignacion_Tecnico'|'Reasignacion_Tecnico'|'Resolucion';actor:string;oldValue:string|null;newValue:string|null;
  occurredAt:string;publicDetail:string|null;technicalOwner:string|null;notificationId:number|null;notificationStatus:'PENDIENTE'|'PROCESANDO'|'ENVIADA'|'FALLIDA'|null;
  attempts:number;nextAttemptAt:string|null;lastError:string|null;sentAt:string|null;eventStatus?:'PENDIENTE'|'VINCULADO'|'RESERVADO'|'SUPERADO';
}
export interface SupportTicketHistoricalNotificationResult { notificationId:number;status:'PENDIENTE'|'PROCESANDO'|'ENVIADA'|'FALLIDA'|'CONFIRMACION_REQUERIDA';eventCount:number;message:string;confirmationRequired:boolean;earlierEvents:SupportTicketHistoricalEvent[]; }
export interface SupportTicketReviewMessage {
  id:number;gmailMessageId:string;status:'FALLIDO'|'REVISION_MANUAL'|'IGNORADO'|'DESCARTADO'|'PENDIENTE'|'PROCESADO';capturedAt:string;receivedAt:string|null;
  sender:string|null;subject:string;body:string;reason:string|null;attempts:number;ticketId:number|null;ticketCode:string|null;
  conversationStatus:string;ambiguousTicketCodes:boolean;requiresAssociation:boolean;
}
export interface SupportTicketLabelSyncStatus {
  enabled:boolean;status:{reconciliation:{phase:string;cursorTicketId:number;ticketsReviewed:number;eligibleMessages:number;omittedMessages:number;errors:number;lastError:string|null;startedAt:string|null;finishedAt:string|null;totalTickets:number};queueCounts:Record<string,number>;recentErrors:{messageId:number;status:string;attempts:number;error:string;updatedAt:string}[]};
}
