CREATE TABLE account (
 id int primary key auto_increment, login varchar(32) unique not null,label varchar(48) not null, passhash varchar(100) not null, kind varchar(12) not null,
 balance bigint not null default 0, points int default 0, passes int default 0, grade varchar(8) default '普通', banned date,
 blocked int default 0, enabled int default 1, revision int default 1, created datetime not null,
 check(balance>=0 and points>=0 and passes>=0)
);
CREATE TABLE device (id int primary key auto_increment, machine varchar(50) unique not null, model varchar(50), room varchar(50), units int, state varchar(8), revision int default 1);
CREATE TABLE policy (id int primary key,daily int,weekly int,monthly int,annual int,future int, minutes int,cancelmin int,fixedback bigint,penalty int,daysban int,revision int default 1);
INSERT INTO policy VALUES(1,4,12,50,500,30,15,60,0,3,7,1);
CREATE TABLE audit (id int primary key auto_increment,actor varchar(32),event varchar(32),target varchar(128),result varchar(12),created datetime);
CREATE TABLE notice (id int primary key auto_increment,recipient int,content varchar(512),created datetime,index(recipient,id));
CREATE TABLE request_log (token varchar(48) primary key, actor int, fingerprint varchar(64), ref int);
CREATE TABLE project (
 id int primary key auto_increment,device int not null,title varchar(50),category varchar(25),instructions varchar(200),cover varchar(48),layout varchar(10),tone varchar(10),
 opening varchar(5),closing varchar(5),duration int,weekdays varchar(7),days int,todayok int,capacity int,daycap int,
 charge varchar(8),price bigint,weekend bigint,peak varchar(5),extra bigint,deposit bigint,discount int,minimum varchar(8),
 question varchar(48),mandatory int,charsmax int,approval int,enabled int,revision int default 1,
 unique(device,title),foreign key(device) references device(id)
);
CREATE TABLE exception_slot(id int primary key auto_increment,device int,day date,pattern varchar(12),weekdays varchar(7),opening varchar(5),closing varchar(5),reason varchar(80),enabled int,revision int default 1,foreign key(device) references device(id));
CREATE TABLE booking (
 id int primary key auto_increment,customer int,actor int,project int,device int,day date,opening varchar(5),closing varchar(5),span varchar(320),
 machine varchar(50),room varchar(50),title varchar(50),charge varchar(8),total bigint,deposit bigint,paid bigint default 0,returned bigint default 0,usedpoints int default 0,usedpass int default 0,
 contact varchar(32),phone varchar(16),parking varchar(40),agent varchar(32),question varchar(48),memo varchar(200),
 state varchar(16),code varchar(32) unique,approval int,cancelmin int,fixedback bigint,created datetime,updated datetime,expires datetime,reminded int default 0,arrival datetime,finished datetime,revision int default 1,
 index(device,day,state),index(project,day,state),index(customer,day),index(state,expires),foreign key(customer) references account(id),foreign key(project) references project(id));
CREATE TABLE segment(booking int,opening varchar(5),closing varchar(5),price bigint,capacity int,primary key(booking,opening),foreign key(booking) references booking(id));
CREATE TABLE ledger (id int primary key auto_increment,customer int,actor int,operation varchar(16),delta bigint,balance bigint,points int,passes int,cash bigint,booking int,created datetime,memo varchar(80),unique(booking,operation));
